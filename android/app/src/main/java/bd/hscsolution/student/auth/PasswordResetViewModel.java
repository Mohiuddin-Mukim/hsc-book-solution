package bd.hscsolution.student.auth;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import bd.hscsolution.student.network.AuthApi;
import bd.hscsolution.student.network.ApiException;

public final class PasswordResetViewModel extends ViewModel {
    public sealed interface State permits State.Idle, State.Loading, State.OtpSent, State.Verified, State.Completed, State.Error {
        record Idle() implements State {}
        record Loading() implements State {}
        record OtpSent(String challengeId, long resendAfterSeconds, String message) implements State {}
        record Verified(String resetToken, long expiresInSeconds) implements State {}
        record Completed(String message) implements State {}
        record Error(String message) implements State {}
    }

    private final AuthRepository repo;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<State> state = new MutableLiveData<>(new State.Idle());

    public PasswordResetViewModel(AuthRepository repo) { this.repo = repo; }
    public LiveData<State> state() { return state; }

    public void requestOtp(String email) {
        state.postValue(new State.Loading());
        executor.execute(() -> {
            try { AuthApi.PasswordResetRequestResponse r = repo.requestPasswordOtp(email.trim()); state.postValue(new State.OtpSent(r.challengeId(), r.resendAfterSeconds(), r.message())); }
            catch (Exception e) { state.postValue(new State.Error(message(e))); }
        });
    }
    public void verifyOtp(String challengeId, String otp) {
        state.postValue(new State.Loading());
        executor.execute(() -> {
            try { AuthApi.VerifyOtpResponse r = repo.verifyPasswordOtp(challengeId, otp.trim()); state.postValue(new State.Verified(r.resetToken(), r.resetTokenExpiresInSeconds())); }
            catch (Exception e) { state.postValue(new State.Error(message(e))); }
        });
    }
    public void reset(String token, String password) {
        state.postValue(new State.Loading());
        executor.execute(() -> {
            try { state.postValue(new State.Completed(repo.resetPassword(token, password).message())); }
            catch (Exception e) { state.postValue(new State.Error(message(e))); }
        });
    }
    private String message(Exception e) {
        if (e instanceof ApiException a) return a.error().message();
        return e.getMessage() == null ? "Something went wrong. Please try again." : e.getMessage();
    }
    @Override protected void onCleared() { executor.shutdownNow(); }
}
