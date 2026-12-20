package bd.hscsolution.analytics;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AnalyticsServicePaginationTest {
    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void returnsTotalCountAndUsesStableOffsetPagination() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(26L);
        when(db.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        AnalyticsService service = new AnalyticsService(
                db, new ObjectMapper(), new AnalyticsProperties(100, 8192, 90, 730, 365, 5));

        AnalyticsDtos.EventPage result = service.events(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-20"),
                null, null, null, null, null, 1, 25);

        assertEquals(26L, result.count());
        assertEquals(1, result.page());
        assertEquals(25, result.pageSize());
        assertEquals(2, result.totalPages());

        var sql = org.mockito.ArgumentCaptor.forClass(String.class);
        var mapper = org.mockito.ArgumentMatchers.<RowMapper<AnalyticsDtos.EventRow>>any();
        var args = org.mockito.ArgumentCaptor.forClass(Object[].class);
        verify(db).query(sql.capture(), mapper, args.capture());
        assertTrue(sql.getValue().contains("order by event_time desc, id desc limit ? offset ?"));
        Object[] queryArgs = args.getValue();
        assertEquals(25, queryArgs[queryArgs.length - 2]);
        assertEquals(25L, queryArgs[queryArgs.length - 1]);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void clampsPageSizeToMaximumOfOneHundred() {
        JdbcTemplate db = mock(JdbcTemplate.class);
        when(db.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(db.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        AnalyticsService service = new AnalyticsService(
                db, new ObjectMapper(), new AnalyticsProperties(100, 8192, 90, 730, 365, 5));

        AnalyticsDtos.EventPage result = service.events(
                LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-20"),
                null, null, null, null, null, -1, 500);

        assertEquals(0, result.page());
        assertEquals(100, result.pageSize());
        assertEquals(0, result.totalPages());
    }
}
