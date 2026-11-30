package bd.hscsolution.student.analytics;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import bd.hscsolution.student.AppDatabase;
import bd.hscsolution.student.network.ApiClient;
import retrofit2.Response;
import java.lang.reflect.Type;
import java.util.*;

public final class AnalyticsUploadWorker extends Worker {
    private final Gson gson = new Gson();
    public AnalyticsUploadWorker(@NonNull Context context,@NonNull WorkerParameters params){super(context,params);}

    @NonNull @Override public Result doWork() {
        AppDatabase db = AppDatabase.get(getApplicationContext());
        List<AnalyticsEventEntity> rows = db.analyticsEventDao().pending(100);
        if (rows.isEmpty()) return Result.success();
        List<AnalyticsModels.EventRequest> events = new ArrayList<>();
        Type mapType = new TypeToken<Map<String,Object>>(){}.getType();
        for (AnalyticsEventEntity r : rows) {
            try { events.add(new AnalyticsModels.EventRequest(r.id,r.eventName,r.eventTime,gson.fromJson(r.propertiesJson,mapType))); }
            catch (Exception e) { db.analyticsEventDao().deleteByIds(List.of(r.id)); }
        }
        if (events.isEmpty()) return Result.success();
        try {
            Response<AnalyticsModels.BatchResponse> response = new ApiClient(getApplicationContext())
                    .analyticsApi().upload(new AnalyticsModels.BatchRequest(events)).execute();
            if (response.isSuccessful()) {
                List<String> ids = new ArrayList<>(); for (AnalyticsModels.EventRequest e:events) ids.add(e.id());
                db.analyticsEventDao().deleteByIds(ids);
                return Result.success();
            }
            if (response.code() == 400) {
                List<String> ids = new ArrayList<>(); for (AnalyticsModels.EventRequest e:events) ids.add(e.id());
                db.analyticsEventDao().deleteByIds(ids);
                return Result.success();
            }
            if (response.code() == 401 || response.code() == 403) return Result.success();
            return Result.retry();
        } catch (Exception e) { return Result.retry(); }
    }
}
