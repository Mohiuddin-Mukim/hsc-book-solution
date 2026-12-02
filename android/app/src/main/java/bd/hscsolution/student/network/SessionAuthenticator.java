package bd.hscsolution.student.network;

import bd.hscsolution.student.auth.AuthManager;
import bd.hscsolution.student.auth.SessionEvents;
import java.io.IOException;
import okhttp3.Authenticator;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;

/** Refreshes an expired access token once; never logs token values. */
public final class SessionAuthenticator implements Authenticator {
    private final AuthManager manager;
    private final AuthApi api;
    public SessionAuthenticator(AuthManager manager, AuthApi api) { this.manager = manager; this.api = api; }

    @Override public synchronized Request authenticate(Route route, Response response) throws IOException {
        if (responseCount(response) >= 2) return null;
        try {
            var current = manager.load();
            if (current == null) return null;
            String failedAccess = response.request().header("Authorization");
            String currentAccess = current.accessToken() == null ? null : "Bearer " + current.accessToken();
            // Another request may already have rotated the refresh token while this 401 was in flight.
            // Reuse the newly stored access token instead of rotating the old refresh token again.
            if (failedAccess != null && currentAccess != null && !failedAccess.equals(currentAccess)) {
                return response.request().newBuilder().header("Authorization", currentAccess).build();
            }
            var refreshed = api.refresh(new AuthApi.RefreshRequest(current.refreshToken())).execute();
            if (!refreshed.isSuccessful() || refreshed.body() == null) {
                if (refreshed.code() == 401 || refreshed.code() == 403) {
                    manager.clear();
                    SessionEvents.notifyExpired();
                }
                return null;
            }
            manager.saveResponse(refreshed.body());
            var updated = manager.load();
            return response.request().newBuilder()
                    .header("Authorization", "Bearer " + updated.accessToken())
                    .build();
        } catch (Exception e) {
            manager.clear();
            SessionEvents.notifyExpired();
            return null;
        }
    }

    private int responseCount(Response response) {
        int result = 1;
        while ((response = response.priorResponse()) != null) result++;
        return result;
    }
}
