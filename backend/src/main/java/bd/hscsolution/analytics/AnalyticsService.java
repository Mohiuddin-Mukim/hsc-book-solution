package bd.hscsolution.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;

@Service
public class AnalyticsService {
    private static final Set<String> EVENTS = Set.of(
        "CHAPTER_READ","SEARCH_NO_RESULT","DOWNLOAD_COMPLETED","DOWNLOAD_FAILED","IMPORT_OUTCOME","SUBSCRIPTION_FUNNEL","PAYMENT_OUTCOME");
    private static final Set<String> SENSITIVE_KEYS = Set.of(
        "lat","latitude","lng","longitude","gps","location","address","ip","deviceId","imei","mac","email","phone","mobile");

    private final JdbcTemplate db;
    private final ObjectMapper mapper;
    private final AnalyticsProperties props;

    public AnalyticsService(JdbcTemplate db, ObjectMapper mapper, AnalyticsProperties props) {
        this.db = db; this.mapper = mapper; this.props = props;
    }

    @Transactional
    public AnalyticsDtos.BatchResponse ingest(UUID userId, AnalyticsDtos.BatchRequest request) {
        if (request.events().size() > props.maxBatchSize()) throw bad("Analytics batch is too large");
        int accepted=0, duplicates=0;
        for (AnalyticsDtos.EventRequest e : request.events()) {
            validate(e);
            String json;
            try { json = mapper.writeValueAsString(e.properties()); }
            catch (Exception ex) { throw bad("Invalid analytics properties"); }
            int inserted = db.update("""
                insert into analytics_event(id,user_id,event_name,event_time,properties,event_version)
                values(?,?,?,?,?::jsonb,1) on conflict(id) do nothing
                """, e.id(), userId, e.eventName(), e.eventTime()==null?OffsetDateTime.now():e.eventTime(), json);
            if (inserted == 1) accepted++; else duplicates++;
        }
        return new AnalyticsDtos.BatchResponse(accepted, duplicates);
    }

    private void validate(AnalyticsDtos.EventRequest e) {
        if (!EVENTS.contains(e.eventName())) throw bad("Unsupported analytics event: " + e.eventName());
        OffsetDateTime t = e.eventTime()==null?OffsetDateTime.now():e.eventTime();
        OffsetDateTime now=OffsetDateTime.now();
        if (t.isBefore(now.minusDays(props.maxPastDays())) || t.isAfter(now.plusMinutes(props.maxFutureMinutes())))
            throw bad("Analytics event time is outside the allowed window");
        if (e.properties().size() > 24) throw bad("Too many analytics properties");
        e.properties().keySet().forEach(k -> { if (k==null || k.length()>60 || SENSITIVE_KEYS.contains(k)) throw bad("Unsupported analytics property"); });
        try {
            String json=mapper.writeValueAsString(e.properties());
            if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > props.maxPropertyBytes())
                throw bad("Analytics properties are too large");
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) { throw bad("Invalid analytics properties"); }
        Object duration=e.properties().get("durationMs");
        if (duration instanceof Number n && (n.longValue()<0 || n.longValue()>3_600_000L))
            throw bad("Unrealistic duration");
    }

    @Transactional
    public void recordServerEvent(UUID userId, String eventName, Map<String,Object> properties) {
        UUID id=UUID.randomUUID();
        try {
            String json=mapper.writeValueAsString(properties==null?Map.of():properties);
            db.update("insert into analytics_event(id,user_id,event_name,event_time,properties,event_version) values(?,?,?,?,?::jsonb,1)", id,userId,eventName,OffsetDateTime.now(),json);
        } catch (Exception ignored) {}
    }

    @Transactional
    public int aggregate(LocalDate from, LocalDate to) {
        db.update("delete from analytics_daily_metric where metric_date between ? and ?", from,to);
        int rows=0;
        String sql="""
            select event_time::date metric_date,event_name,count(*) metric_count,
                   coalesce(sum(case when (properties->>'durationMs') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'durationMs')::numeric
                         when (properties->>'amountMinor') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'amountMinor')::numeric else 0 end),0) metric_sum
            from analytics_event where event_time>=? and event_time<? group by event_time::date,event_name
            """;
        rows += db.update("insert into analytics_daily_metric(metric_date,event_name,dimension_key,dimension_value,metric_count,metric_sum) "+
            "select metric_date,event_name,'TOTAL','ALL',metric_count,metric_sum from ("+sql+") x", from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(), to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
        rows += db.update("""
            insert into analytics_daily_metric(metric_date,event_name,dimension_key,dimension_value,metric_count,metric_sum)
            select event_time::date,event_name,
                   case when event_name='CHAPTER_READ' then 'chapterId'
                        when event_name='SEARCH_NO_RESULT' then 'query'
                        when event_name in ('DOWNLOAD_COMPLETED','DOWNLOAD_FAILED') then 'result'
                        when event_name='IMPORT_OUTCOME' then 'status'
                        when event_name='SUBSCRIPTION_FUNNEL' then 'stage'
                        when event_name='PAYMENT_OUTCOME' then 'status' else 'dimension' end,
                   case when event_name='CHAPTER_READ' then coalesce(properties->>'chapterId','UNKNOWN')
                        when event_name='SEARCH_NO_RESULT' then left(coalesce(properties->>'query','UNKNOWN'),160)
                        when event_name in ('DOWNLOAD_COMPLETED','DOWNLOAD_FAILED') then event_name
                        when event_name='IMPORT_OUTCOME' then coalesce(properties->>'status','UNKNOWN')
                        when event_name='SUBSCRIPTION_FUNNEL' then coalesce(properties->>'stage','UNKNOWN')
                        when event_name='PAYMENT_OUTCOME' then coalesce(properties->>'status','UNKNOWN') else 'ALL' end,
                   count(*),coalesce(sum(case when (properties->>'durationMs') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'durationMs')::numeric
                         when (properties->>'amountMinor') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'amountMinor')::numeric else 0 end),0)
            from analytics_event where event_time>=? and event_time<?
            group by event_time::date,event_name,4
            """, from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(), to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
        return rows;
    }

    @Transactional
    public int aggregateRecent() { return aggregate(LocalDate.now(ZoneOffset.UTC).minusDays(7), LocalDate.now(ZoneOffset.UTC)); }

    @Scheduled(cron="0 20 2 * * *")
    public void nightlyMaintenance() {
        try {
            LocalDate today=LocalDate.now(ZoneOffset.UTC);
            aggregate(today.minusDays(7),today);
            Integer raw=db.queryForObject("select raw_event_retention_days from analytics_retention_policy where id=1",Integer.class);
            Integer agg=db.queryForObject("select aggregate_retention_days from analytics_retention_policy where id=1",Integer.class);
            db.update("delete from analytics_event where event_time < ?", OffsetDateTime.now().minusDays(raw==null?props.rawEventRetentionDays():raw));
            db.update("delete from analytics_daily_metric where metric_date < ?", today.minusDays(agg==null?props.aggregateRetentionDays():agg));
        } catch (Exception ignored) {}
    }

    public AnalyticsDtos.DashboardResponse dashboard(LocalDate from, LocalDate to) {
        if (from==null) from=LocalDate.now(ZoneOffset.UTC).minusDays(29);
        if (to==null) to=LocalDate.now(ZoneOffset.UTC);
        if (to.isBefore(from) || from.isBefore(to.minusDays(365))) throw bad("Invalid report date range");
        List<AnalyticsDtos.MetricRow> all=rows(from,to,"__TOTAL__");
        return new AnalyticsDtos.DashboardResponse(from,to,all,
            rows(from,to,"CHAPTER_READ"),rows(from,to,"SEARCH_NO_RESULT"),
            rows(from,to,"DOWNLOAD_COMPLETED"),rows(from,to,"IMPORT_OUTCOME"),rows(from,to,"SUBSCRIPTION_FUNNEL"),rows(from,to,"PAYMENT_OUTCOME"));
    }

    private List<AnalyticsDtos.MetricRow> rows(LocalDate from, LocalDate to, String event) {
        if ("__TOTAL__".equals(event)) {
            String sql = "select metric_date,event_name,dimension_key,dimension_value,metric_count,metric_sum from analytics_daily_metric where metric_date between ? and ? and dimension_key='TOTAL' order by metric_date desc,metric_count desc limit 500";
            return db.query(sql, this::map, from, to);
        }
        if (event == null) {
            String sql = "select metric_date,event_name,dimension_key,dimension_value,metric_count,metric_sum from analytics_daily_metric where metric_date between ? and ? order by metric_date desc,metric_count desc limit 500";
            return db.query(sql, this::map, from, to);
        }
        String sql = "select metric_date,event_name,dimension_key,dimension_value,metric_count,metric_sum from analytics_daily_metric where metric_date between ? and ? and event_name=? order by metric_date desc,metric_count desc limit 500";
        return db.query(sql, this::map, from, to, event);
    }

    private AnalyticsDtos.MetricRow map(java.sql.ResultSet rs, int i) throws java.sql.SQLException {
        return new AnalyticsDtos.MetricRow(
                rs.getObject(1, LocalDate.class),
                rs.getString(2),
                rs.getString(3),
                rs.getString(4),
                rs.getLong(5),
                rs.getBigDecimal(6)
        );
    }

    private static ResponseStatusException bad(String m) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, m);
    }
}
