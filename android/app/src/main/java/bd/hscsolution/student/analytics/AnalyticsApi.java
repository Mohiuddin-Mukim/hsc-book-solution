package bd.hscsolution.student.analytics;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.POST;

public interface AnalyticsApi {
    @POST("analytics/events/batch")
    Call<AnalyticsModels.BatchResponse> upload(@Body AnalyticsModels.BatchRequest request);
}
