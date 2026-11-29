package bd.hscsolution.student.device;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class DeviceViewModel extends ViewModel {
    public sealed interface State permits Loading, Ready, Error, ActionDone {}
    public record Loading() implements State {}
    public record Ready(List<DeviceModels.Device> devices, DeviceModels.Policy policy) implements State {}
    public record Error(String message) implements State {}
    public record ActionDone(String message) implements State {}

    private final DeviceRepository repo;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public DeviceViewModel(DeviceRepository repo) { this.repo = repo; }
    public LiveData<State> state() { return state; }

    public void load() {
        state.postValue(new Loading());
        executor.execute(() -> {
            try { state.postValue(new Ready(repo.devices(), repo.policy())); }
            catch (Exception e) { state.postValue(new Error(message(e))); }
        });
    }

    public void signOutOthers() {
        state.postValue(new Loading());
        executor.execute(() -> {
            try {
                var r = repo.signOutOthers();
                state.postValue(new ActionDone(r.message() + " (" + r.revokedSessionCount() + " session(s))"));
                load();
            } catch (Exception e) { state.postValue(new Error(message(e))); }
        });
    }

    private String message(Exception e) {
        if (e instanceof bd.hscsolution.student.network.ApiException ae) return ae.error().message();
        return e.getMessage() == null ? "Could not load device information." : e.getMessage();
    }

    @Override protected void onCleared() { executor.shutdownNow(); }
}
