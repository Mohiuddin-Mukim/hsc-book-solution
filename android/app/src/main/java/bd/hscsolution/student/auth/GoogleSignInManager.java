package bd.hscsolution.student.auth;

import android.app.Activity;
import android.content.Context;
import android.os.CancellationSignal;
import androidx.annotation.NonNull;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialException;
import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public final class GoogleSignInManager {
    public interface Callback {
        void success(String idToken);
        void error(String message);
    }

    private final CredentialManager manager;
    private final Executor executor = Executors.newSingleThreadExecutor();
    private final String serverClientId;

    public GoogleSignInManager(Context context, String serverClientId) {
        this.manager = CredentialManager.create(context.getApplicationContext());
        this.serverClientId = serverClientId;
    }

    public void signIn(Activity activity, Callback callback) {
        if (serverClientId == null || serverClientId.isBlank()) {
            callback.error("Google sign-in is not configured for this app.");
            return;
        }
        String nonce = nonce();
        GetGoogleIdOption option = new GetGoogleIdOption.Builder()
                .setServerClientId(serverClientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setNonce(nonce)
                .build();
        GetCredentialRequest request = new GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build();

        manager.getCredentialAsync(
                activity,
                request,
                new CancellationSignal(),
                executor,
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        try {
                            Credential credential = result.getCredential();
                            if (credential instanceof CustomCredential custom
                                    && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(custom.getType())) {
                                GoogleIdTokenCredential google = GoogleIdTokenCredential.createFrom(custom.getData());
                                callback.success(google.getIdToken());
                            } else {
                                callback.error("Google account credential was not returned.");
                            }
                        } catch (Exception e) {
                            callback.error("Could not read the Google sign-in result.");
                        }
                    }

                    @Override
                    public void onError(@NonNull GetCredentialException e) {
                        String errType = e.getClass().getSimpleName();
                        android.util.Log.e("GoogleSignIn", "GetCredentialException: " + errType, e);
                        String detail = e.getMessage() != null ? e.getMessage() : errType;
                        callback.error("Google sign-in failed (" + errType + "): " + detail);
                    }
                }
        );
    }

    private String nonce() {
        byte[] b = new byte[32];
        new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
}