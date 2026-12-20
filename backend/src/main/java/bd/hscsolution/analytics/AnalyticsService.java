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
        "CHAPTER_READ","SEARCH_NO_RESULT","DOWNLOAD_COMPLETED","DOWNLOAD_FAILED","IMPORT_OUTCOME","SUBSCRIPTION_FUNNEL","PAYMENT_OUTCOME",
        "SCREEN_VIEW","CHAPTER_VIEW","BLOCK_VIEW","QUESTION_VIEW","QUESTION_DETAIL_VIEW","PRACTICE_ACTIVITY","STUDY_TIME","DOWNLOAD_ACTION","APP_STATE",
        "SESSION_START","SESSION_END","WEB_INTERACTION");
    private static final Set<String> ANONYMOUS_WEB_EVENTS = Set.of(
        "SCREEN_VIEW", "SESSION_START", "SESSION_END", "WEB_INTERACTION", "CHAPTER_VIEW",
        "CHAPTER_READ", "QUESTION_VIEW", "QUESTION_DETAIL_VIEW", "STUDY_TIME",
        "SEARCH_NO_RESULT", "SUBSCRIPTION_FUNNEL");
    private static final Set<String> SENSITIVE_KEYS = Set.of(
        "lat","latitude","lng","longitude","gps","location","address","ip","deviceid","imei","mac","email","phone","mobile");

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
            Map<String,Object> p = e.properties();
            boolean offline = "OFFLINE".equalsIgnoreCase(String.valueOf(p.getOrDefault("captureMode", "")))
                    || Boolean.TRUE.equals(p.get("offlineCaptured"));
            String platform = normalizePlatform(p.get("clientPlatform"));
            if (userId == null && (!"WEB".equals(platform) || !ANONYMOUS_WEB_EVENTS.contains(e.eventName())))
                throw bad("Anonymous analytics is limited to public web activity");
            String sessionId = stringOr(p.get("sessionId"), null, 80);
            Long durationMs = boundedLong(p.get("durationMs"));
            Long activeDurationMs = boundedLong(p.get("activeDurationMs"));
            int inserted = db.update("""
                insert into analytics_event(id,user_id,event_name,event_time,properties,event_version,
                    captured_offline,client_platform,app_version,feature_key,screen_name,chapter_id,block_id,question_id,
                    sync_received_at,session_id,session_duration_ms,active_duration_ms)
                values(?,?,?,?,?::jsonb,1,?,?,?,?,?,?,?,?,now(),?,?,?) on conflict(id) do nothing
                """, e.id(), userId, e.eventName(), e.eventTime()==null?OffsetDateTime.now():e.eventTime(), json,
                    offline, platform, stringOr(p.get("appVersion"),null,40),
                    stringOr(p.get("featureKey"),null,80), stringOr(p.get("screenName"),null,100),
                    stringOr(p.get("chapterId"),null,80), stringOr(p.get("blockId"),null,80),
                    stringOr(p.get("questionId"),null,80), sessionId, durationMs, activeDurationMs);
            if (inserted == 1) accepted++; else duplicates++;
        }
        return new AnalyticsDtos.BatchResponse(accepted, duplicates);
    }

    private static String normalizePlatform(Object value) {
        String platform = stringOr(value, "UNKNOWN", 24).toUpperCase(Locale.ROOT);
        if (Set.of("MOBILE", "MOBILE_APP", "ANDROID_APP").contains(platform)) return "ANDROID";
        if ("IOS_APP".equals(platform)) return "IOS";
        if ("WEBSITE".equals(platform)) return "WEB";
        return Set.of("WEB", "ANDROID", "IOS", "UNKNOWN").contains(platform) ? platform : "UNKNOWN";
    }

    private static Long boundedLong(Object value) {
        if (!(value instanceof Number n)) return null;
        long v = n.longValue();
        return v < 0 || v > 86_400_000L ? null : v;
    }

    private static String stringOr(Object value, String fallback, int maxLength) {
        if (value == null) return fallback;
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) return fallback;
        return text.length() > maxLength ? text.substring(0, maxLength) : text;
    }

    public AnalyticsDtos.EventPage events(LocalDate from, LocalDate to, UUID userId,
                                           String eventName, String featureKey, String platform,
                                           Boolean offlineOnly, int page, int pageSize) {
        if (from == null) from = LocalDate.now(ZoneOffset.UTC).minusDays(29);
        if (to == null) to = LocalDate.now(ZoneOffset.UTC);
        if (to.isBefore(from) || from.isBefore(to.minusDays(365))) throw bad("Invalid report date range");

        int requestedPage = Math.max(0, Math.min(1_000_000, page));
        int safePageSize = Math.max(1, Math.min(100, pageSize));

        StringBuilder where = new StringBuilder(" from analytics_event where event_time>=? and event_time<?");
        List<Object> filterArgs = new ArrayList<>();
        filterArgs.add(from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
        filterArgs.add(to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
        if (userId != null) { where.append(" and user_id=?"); filterArgs.add(userId); }
        if (eventName != null && !eventName.isBlank()) { where.append(" and event_name=?"); filterArgs.add(eventName.trim()); }
        if (featureKey != null && !featureKey.isBlank()) {
            where.append(" and (feature_key ilike ? or screen_name ilike ? or chapter_id ilike ?)");
            String like = "%" + featureKey.trim() + "%";
            filterArgs.add(like); filterArgs.add(like); filterArgs.add(like);
        }
        if (platform != null && !platform.isBlank()) { where.append(" and client_platform=?"); filterArgs.add(normalizePlatform(platform)); }
        if (offlineOnly != null) { where.append(" and captured_offline=?"); filterArgs.add(offlineOnly); }

        Long total = db.queryForObject("select count(*)" + where, Long.class, filterArgs.toArray());
        long totalCount = total == null ? 0L : total;
        int totalPages = (int) Math.min(Integer.MAX_VALUE,
                totalCount == 0 ? 0 : (totalCount + safePageSize - 1) / safePageSize);
        int safePage = totalPages == 0 ? 0 : Math.min(requestedPage, totalPages - 1);
        long offset = (long) safePage * safePageSize;
        List<Object> pageArgs = new ArrayList<>(filterArgs);
        pageArgs.add(safePageSize);
        pageArgs.add(offset);
        String sql = """
            select id,user_id,event_name,event_time,captured_offline,sync_received_at,
                   client_platform,app_version,feature_key,screen_name,chapter_id,block_id,question_id,
                   session_id,session_duration_ms,active_duration_ms
            """ + where + " order by event_time desc, id desc limit ? offset ?";
        List<AnalyticsDtos.EventRow> rows = db.query(sql, (rs, i) ->
                new AnalyticsDtos.EventRow(
                    rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                    rs.getString("event_name"), rs.getObject("event_time", OffsetDateTime.class),
                    rs.getBoolean("captured_offline"), rs.getObject("sync_received_at", OffsetDateTime.class),
                    rs.getString("client_platform"), rs.getString("app_version"), rs.getString("feature_key"),
                    rs.getString("screen_name"), rs.getString("chapter_id"), rs.getString("block_id"),
                    rs.getString("question_id"), rs.getString("session_id"),
                    (Long) rs.getObject("session_duration_ms"), (Long) rs.getObject("active_duration_ms"),
                    Map.of()), pageArgs.toArray());
        return new AnalyticsDtos.EventPage(rows, totalCount, safePage, safePageSize, totalPages);
    }

    private void validate(AnalyticsDtos.EventRequest e) {
        if (!EVENTS.contains(e.eventName())) throw bad("Unsupported analytics event: " + e.eventName());
        OffsetDateTime t = e.eventTime()==null?OffsetDateTime.now():e.eventTime();
        OffsetDateTime now=OffsetDateTime.now();
        if (t.isBefore(now.minusDays(props.maxPastDays())) || t.isAfter(now.plusMinutes(props.maxFutureMinutes())))
            throw bad("Analytics event time is outside the allowed window");
        if (e.properties().size() > 24) throw bad("Too many analytics properties");
        e.properties().keySet().forEach(k -> { if (k==null || k.length()>60 || SENSITIVE_KEYS.contains(k.toLowerCase(Locale.ROOT))) throw bad("Unsupported analytics property"); });
        try {
            String json=mapper.writeValueAsString(e.properties());
            if (json.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > props.maxPropertyBytes())
                throw bad("Analytics properties are too large");
        } catch (ResponseStatusException ex) { throw ex; }
        catch (Exception ex) { throw bad("Invalid analytics properties"); }
        Object duration=e.properties().get("durationMs");
        long maxDuration = "SESSION_END".equals(e.eventName()) ? 86_400_000L : 3_600_000L;
        if (duration instanceof Number n && (n.longValue()<0 || n.longValue()>maxDuration))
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
                   coalesce(sum(case when event_name='IMPORT_OUTCOME' then case when properties->>'successRows' ~ '^[0-9]+$' or properties->>'errorRows' ~ '^[0-9]+$' then (case when properties->>'successRows' ~ '^[0-9]+$' then (properties->>'successRows')::numeric else 0 end)+(case when properties->>'errorRows' ~ '^[0-9]+$' then (properties->>'errorRows')::numeric else 0 end) when properties->>'rows' ~ '^[0-9]+$' then (properties->>'rows')::numeric else 0 end
                         when (properties->>'durationMs') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'durationMs')::numeric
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
                        when event_name='SEARCH_NO_RESULT' then left(coalesce(properties->>'queryCategory',properties->>'query','UNKNOWN'),160)
                        when event_name in ('DOWNLOAD_COMPLETED','DOWNLOAD_FAILED') then event_name
                        when event_name='IMPORT_OUTCOME' then coalesce(properties->>'status','UNKNOWN')
                        when event_name='SUBSCRIPTION_FUNNEL' then coalesce(properties->>'stage','UNKNOWN')
                        when event_name='PAYMENT_OUTCOME' then coalesce(properties->>'status','UNKNOWN') else 'ALL' end,
                   count(*),coalesce(sum(case when event_name='IMPORT_OUTCOME' then case when properties->>'successRows' ~ '^[0-9]+$' or properties->>'errorRows' ~ '^[0-9]+$' then (case when properties->>'successRows' ~ '^[0-9]+$' then (properties->>'successRows')::numeric else 0 end)+(case when properties->>'errorRows' ~ '^[0-9]+$' then (properties->>'errorRows')::numeric else 0 end) when properties->>'rows' ~ '^[0-9]+$' then (properties->>'rows')::numeric else 0 end
                         when (properties->>'durationMs') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'durationMs')::numeric
                         when (properties->>'amountMinor') ~ '^[0-9]+(\\.[0-9]+)?$' then (properties->>'amountMinor')::numeric else 0 end),0)
            from analytics_event where event_time>=? and event_time<?
            group by event_time::date,event_name,4
            """, from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(), to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
        rows += db.update("""
            insert into analytics_daily_metric(metric_date,event_name,dimension_key,dimension_value,metric_count,metric_sum)
            select event_time::date,event_name,'platform',client_platform,count(*),
                   coalesce(sum(coalesce(session_duration_ms,active_duration_ms,0)),0)
            from analytics_event where event_time>=? and event_time<?
            group by event_time::date,event_name,client_platform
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
            rows(from,to,"DOWNLOAD_COMPLETED"),rows(from,to,"IMPORT_OUTCOME"),rows(from,to,"SUBSCRIPTION_FUNNEL"),paymentOutcomeRows(from,to),
            platformBreakdown(from,to), trafficTrend(from,to), sessionMetrics(from,to), crossPlatformUsers(from,to));
    }



    private List<AnalyticsDtos.MetricRow> platformBreakdown(LocalDate from, LocalDate to) {
        String sql = """
            select ?::date as metric_date, 'PLATFORM_USAGE' as event_name, 'platform' as dimension_key,
                   client_platform as dimension_value, count(*) as metric_count,
                   count(distinct coalesce(user_id::text, 'anonymous:' || coalesce(properties->>'visitorId', session_id, id::text))) as metric_sum
            from analytics_event where event_time>=? and event_time<?
            group by client_platform order by metric_count desc
            """;
        return db.query(sql, this::map, from,
            from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(),
            to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
    }

    private List<AnalyticsDtos.MetricRow> trafficTrend(LocalDate from, LocalDate to) {
        String sql = """
            select event_time::date as metric_date, 'SCREEN_VIEW' as event_name,
                   'platform' as dimension_key, client_platform as dimension_value,
                   count(*) as metric_count, 0::numeric as metric_sum
            from analytics_event where event_time>=? and event_time<? and event_name='SCREEN_VIEW'
            group by event_time::date, client_platform order by metric_date, client_platform
            """;
        return db.query(sql, this::map,
            from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(),
            to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
    }

    private List<AnalyticsDtos.SessionMetric> sessionMetrics(LocalDate from, LocalDate to) {
        return db.query("""
            select client_platform, count(*) as sessions, count(distinct user_id) as unique_users,
                   coalesce(sum(duration_ms),0) as total_duration_ms,
                   coalesce(avg(duration_ms),0)::bigint as average_duration_ms,
                   coalesce(sum(active_ms),0) as total_active_duration_ms
            from (
              select session_id, client_platform, max(user_id::text)::uuid as user_id,
                     max(session_duration_ms) as duration_ms, max(active_duration_ms) as active_ms
              from analytics_event where event_time>=? and event_time<? and event_name in ('SESSION_END','APP_STATE')
                and session_duration_ms is not null and session_id is not null
              group by session_id, client_platform
            ) sessions
            group by client_platform order by sessions desc
            """, (rs,i) -> new AnalyticsDtos.SessionMetric(rs.getString(1),rs.getLong(2),rs.getLong(3),
                rs.getLong(4),rs.getLong(5),rs.getLong(6)),
            from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(),
            to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
    }

    private long crossPlatformUsers(LocalDate from, LocalDate to) {
        Long value = db.queryForObject("""
            select count(*) from (
              select user_id from analytics_event where user_id is not null and event_time>=? and event_time<?
              group by user_id having count(distinct client_platform) filter(where client_platform in ('WEB','ANDROID','IOS')) > 1
            ) cross_platform
            """, Long.class,
            from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(),
            to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
        return value == null ? 0 : value;
    }

    private List<AnalyticsDtos.MetricRow> paymentOutcomeRows(LocalDate from, LocalDate to) {
        // Payment outcomes are sourced from the transactional commerce tables, not client analytics events.
        // This keeps the panel populated even when older app versions never emitted PAYMENT_OUTCOME.
        String sql = """
            select coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)::date as metric_date, 'PAYMENT_OUTCOME' as event_name,
                   'status' as dimension_key,
                   case when mpr.status='APPROVED' then 'PAID'
                        when mpr.status='REJECTED' then 'REJECTED'
                        when co.status='PAID' then 'PAID'
                        when co.status='FAILED' then 'FAILED'
                        else co.status end as dimension_value,
                   count(*) as metric_count,
                   coalesce(sum(case when co.status='PAID' or mpr.status='APPROVED' then co.amount_minor else 0 end),0) as metric_sum
            from customer_order co
            left join manual_payment_request mpr on mpr.order_id=co.id
            left join payment p on p.order_id=co.id
            where coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)>=? and coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)<?
            group by coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)::date,4
            order by metric_date desc, metric_count desc
            limit 500
            """;
        return db.query(sql, this::map,
                from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime(),
                to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime());
    }

    public Map<String,Object> financialReport(LocalDate from, LocalDate to) {
        if (from==null) from=LocalDate.now(ZoneOffset.UTC).minusDays(29);
        if (to==null) to=LocalDate.now(ZoneOffset.UTC);
        if (to.isBefore(from) || from.isBefore(to.minusDays(365))) throw bad("Invalid report date range");
        OffsetDateTime start=from.atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        OffsetDateTime end=to.plusDays(1).atStartOfDay(ZoneOffset.UTC).toOffsetDateTime();
        Map<String,Object> totals=db.queryForMap("""
            select count(*) as orders,
              count(*) filter(where co.status='PAID' or mpr.status='APPROVED') as successful_orders,
              count(*) filter(where co.status='PENDING' and coalesce(mpr.status,'PENDING')='PENDING') as pending_orders,
              count(*) filter(where co.status='FAILED' or mpr.status='REJECTED') as unsuccessful_orders,
              count(distinct co.user_id) filter(where co.status='PAID' or mpr.status='APPROVED') as paying_users,
              coalesce(sum(co.amount_minor) filter(where co.status='PAID' or mpr.status='APPROVED'),0) as gross_revenue_minor,
              coalesce(avg(co.amount_minor) filter(where co.status='PAID' or mpr.status='APPROVED'),0) as average_order_minor
            from customer_order co left join manual_payment_request mpr on mpr.order_id=co.id left join payment p on p.order_id=co.id
            where coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)>=? and coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)<?
            """,start,end);
        List<Map<String,Object>> byPlan=db.queryForList("""
            select co.plan_id,pl.name as plan_name,count(*) as orders,
              count(*) filter(where co.status='PAID' or mpr.status='APPROVED') as paid_orders,
              coalesce(sum(co.amount_minor) filter(where co.status='PAID' or mpr.status='APPROVED'),0) as revenue_minor
            from customer_order co join plan pl on pl.id=co.plan_id
            left join manual_payment_request mpr on mpr.order_id=co.id left join payment p on p.order_id=co.id
            where coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)>=? and coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)<?
            group by co.plan_id,pl.name order by revenue_minor desc,orders desc
            """,start,end);
        List<Map<String,Object>> byMethod=db.queryForList("""
            select coalesce(mpr.payment_method,p.provider,'UNKNOWN') as method,count(*) as orders,
              count(*) filter(where co.status='PAID' or mpr.status='APPROVED') as paid_orders,
              coalesce(sum(co.amount_minor) filter(where co.status='PAID' or mpr.status='APPROVED'),0) as revenue_minor
            from customer_order co left join payment p on p.order_id=co.id
            left join manual_payment_request mpr on mpr.order_id=co.id
            where coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)>=? and coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)<?
            group by 1 order by revenue_minor desc
            """,start,end);
        List<Map<String,Object>> byDay=db.queryForList("""
            select coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)::date as date,count(*) filter(where co.status='PAID' or mpr.status='APPROVED') as paid_orders,
              coalesce(sum(co.amount_minor) filter(where co.status='PAID' or mpr.status='APPROVED'),0) as revenue_minor
            from customer_order co left join manual_payment_request mpr on mpr.order_id=co.id left join payment p on p.order_id=co.id
            where coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)>=? and coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)<? group by coalesce(mpr.reviewed_at,p.paid_at,p.verified_at,co.created_at)::date order by date
            """,start,end);
        return Map.of("from",from,"to",to,"totals",totals,"byPlan",byPlan,"byMethod",byMethod,"byDay",byDay);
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
