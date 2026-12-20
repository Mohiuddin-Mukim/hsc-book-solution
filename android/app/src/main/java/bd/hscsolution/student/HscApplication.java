package bd.hscsolution.student;
import android.app.Application;
public final class HscApplication extends Application {
    private AppContainer container;
    @Override public void onCreate() { super.onCreate();
        bd.hscsolution.student.theme.ThemeManager.apply(this); // apply saved theme before any screen draws
        container = new AppContainer(this);
        bd.hscsolution.student.offline.WorkScheduler.scheduleAnalyticsUpload(this); }
    public AppContainer container() { return container; }
}
