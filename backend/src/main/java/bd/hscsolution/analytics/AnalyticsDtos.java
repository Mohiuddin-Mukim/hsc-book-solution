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
        List<MetricRow> paymentOutcomes
    ) {}
}
