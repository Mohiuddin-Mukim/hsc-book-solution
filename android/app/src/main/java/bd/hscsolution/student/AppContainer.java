package bd.hscsolution.student;

import android.content.Context;
import bd.hscsolution.student.auth.AuthManager;
import bd.hscsolution.student.auth.AuthRepository;
import bd.hscsolution.student.network.ApiClient;
import bd.hscsolution.student.network.AuthApi;

/** Small explicit dependency container; no reflection/code generation is needed for Java. */
public final class AppContainer {
    public final AuthManager authManager;
    public final AuthRepository authRepository;
    public final AppDatabase database;
    public final bd.hscsolution.student.content.ContentRepository contentRepository;
    public final bd.hscsolution.student.commerce.CommerceRepository commerceRepository;
    public final bd.hscsolution.student.device.DeviceRepository deviceRepository;
    public final bd.hscsolution.student.profile.ProfileRepository profileRepository;

    public AppContainer(Context context) {
        ApiClient apiClient = new ApiClient(context);
        authManager = new AuthManager(context);
        AuthApi authApi = apiClient.authApi();
        authRepository = new AuthRepository(authApi, authManager);
        database = AppDatabase.get(context);
        contentRepository = new bd.hscsolution.student.content.ContentRepository(context, apiClient, database, authManager);
        commerceRepository = new bd.hscsolution.student.commerce.CommerceRepository(apiClient);
        deviceRepository = new bd.hscsolution.student.device.DeviceRepository(apiClient);
        profileRepository = new bd.hscsolution.student.profile.ProfileRepository(apiClient);
    }
}
