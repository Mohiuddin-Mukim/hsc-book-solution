package bd.hscsolution.student.profile;

import androidx.lifecycle.*;
import java.util.concurrent.*;
import okhttp3.MultipartBody;

public final class ProfileViewModel extends ViewModel {
    public sealed interface State permits Loading, Ready, Error, Busy, Avatar {}
    public record Loading() implements State {}
    public record Ready(ProfileModels.ProfileResponse data) implements State {}
    public record Error(String message) implements State {}
    public record Busy() implements State {}
    public record Avatar(byte[] bytes) implements State {}

    private final ProfileRepository repo;
    private final MutableLiveData<State> state = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public ProfileViewModel(ProfileRepository repo) { this.repo = repo; }
    public LiveData<State> state() { return state; }

    public void load() {
        state.postValue(new Loading());
        executor.execute(() -> { try { state.postValue(new Ready(repo.get())); }
            catch (Exception e) { state.postValue(new Error(message(e))); } });
    }
    public void update(ProfileModels.UpdateRequest request) {
        executor.execute(() -> { try { state.postValue(new Ready(repo.update(request))); }
            catch (Exception e) { state.postValue(new Error(message(e))); } });
    }
    public void password(ProfileModels.PasswordChangeRequest request) {
        state.postValue(new Busy());
        executor.execute(() -> { try { repo.password(request); state.postValue(new Ready(repo.get())); }
            catch (Exception e) { state.postValue(new Error(message(e))); } });
    }
    public void note(String id, String note) {
        executor.execute(() -> { try { repo.note(id, note); load(); }
            catch (Exception e) { state.postValue(new Error(message(e))); } });
    }
    public void loadAvatar() {
        executor.execute(() -> { try { state.postValue(new Avatar(repo.avatarBytes())); }
            catch (Exception ignored) { /* Avatar is optional; profile remains usable. */ } });
    }
    public void avatar(MultipartBody.Part part) {
        state.postValue(new Busy());
        executor.execute(() -> { try { state.postValue(new Ready(repo.avatar(part))); }
            catch (Exception e) { state.postValue(new Error(message(e))); } });
    }
    private static String message(Exception e) {
        return bd.hscsolution.student.network.UserFacingError.message(e);
    }
    @Override protected void onCleared() { executor.shutdownNow(); }
}
