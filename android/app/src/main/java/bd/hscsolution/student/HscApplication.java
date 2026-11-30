package bd.hscsolution.student;
import android.app.Application;
public final class HscApplication extends Application {
    private AppContainer container;
    @Override public void onCreate() { super.onCreate(); container = new AppContainer(this);
        bd.hscsolution.student.offline.WorkScheduler.scheduleAnalyticsUpload(this); }
    public AppContainer container() { return container; }
}
