package bd.hscsolution.analytics;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.LocalDate;
import java.util.*;

public final class AnalyticsDtos {
    private AnalyticsDtos() {}

    public record EventRequest(
        @NotNull UUID id,
        @NotBlank @Size(max=100) String eventName,
        OffsetDateTime eventTime,
        @NotNull Map<String,Object> properties
    ) {}

    public record BatchRequest(@NotEmpty @Size(max=100) List<@Valid EventRequest> events) {}
    public record BatchResponse(int accepted, int duplicates) {}

    public record EventRow(UUID id, UUID userId, String eventName, OffsetDateTime eventTime,
                           boolean capturedOffline, OffsetDateTime syncReceivedAt,
                           String clientPlatform, String appVersion, String featureKey,
                           String screenName, String chapterId, String blockId, String questionId,
                           String sessionId, Long sessionDurationMs, Long activeDurationMs,
                           Map<String,Object> properties) {}

    public record SessionMetric(String platform, long sessions, long uniqueUsers,
                                long totalDurationMs, long averageDurationMs,
                                long totalActiveDurationMs) {}
    public record EventPage(List<EventRow> items, long count, int page, int pageSize, int totalPages) {}

    public record MetricRow(
        LocalDate date, String eventName, String dimensionKey, String dimensionValue,
        long count, BigDecimal sum
    ) {}

    public record DashboardResponse(
        LocalDate from, LocalDate to,
        List<MetricRow> totals,
        List<MetricRow> contentUsage,
        List<MetricRow> searchGaps,
        List<MetricRow> downloads,
        List<MetricRow> imports,
        List<MetricRow> subscriptionFunnel,
        List<MetricRow> paymentOutcomes,
        List<MetricRow> platformBreakdown,
        List<MetricRow> trafficTrend,
        List<SessionMetric> sessionMetrics,
        long crossPlatformUsers
    ) {}
}
