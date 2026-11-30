package bd.hscsolution.student.analytics;

import java.util.*;

public final class AnalyticsModels {
    private AnalyticsModels() {}
    public record EventRequest(String id, String eventName, String eventTime, Map<String,Object> properties) {}
    public record BatchRequest(List<EventRequest> events) {}
    public record BatchResponse(int accepted, int duplicates) {}
}
