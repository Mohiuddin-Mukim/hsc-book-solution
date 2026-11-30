package bd.hscsolution.analytics;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "analytics")
public record AnalyticsProperties(
    int maxBatchSize,
    int maxPropertyBytes,
    int rawEventRetentionDays,
    int aggregateRetentionDays,
    int maxPastDays,
    int maxFutureMinutes
) {
    public AnalyticsProperties {
        if (maxBatchSize <= 0) maxBatchSize = 100;
        if (maxPropertyBytes <= 0) maxPropertyBytes = 8192;
        if (rawEventRetentionDays < 30) rawEventRetentionDays = 90;
        if (aggregateRetentionDays < 90) aggregateRetentionDays = 730;
        if (maxPastDays < 1) maxPastDays = 7;
        if (maxFutureMinutes < 1) maxFutureMinutes = 5;
    }
}
