package bd.hscsolution.student.network;

import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;
import javax.net.ssl.SSLException;

/** Converts low-level transport/API failures into concise messages suitable for students. */
public final class UserFacingError {
    private UserFacingError() {}

    public static String message(Throwable failure) {
        Throwable root = unwrap(failure);
        if (failure instanceof ApiException api) return apiMessage(api.error());
        if (root instanceof ApiException api) return apiMessage(api.error());
        if (root instanceof UnknownHostException)
            return "The server address could not be reached. Check your internet connection and try again.";
        if (root instanceof ConnectException)
            return "Could not connect to the server. The server may be temporarily unavailable. Please try again.";
        if (root instanceof SocketTimeoutException)
            return "The server is taking too long to respond. Please check your connection and try again.";
        if (root instanceof SSLException)
            return "A secure connection to the server could not be established. Please try again later.";
        if (root instanceof SocketException)
            return "The connection was interrupted. Check your internet connection and try again.";
        if (root instanceof IOException)
            return "The request could not be completed because of a network problem. Please try again.";
        String message = failure == null ? null : failure.getMessage();
        if (message == null || message.isBlank()) return "Something went wrong. Please try again.";
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.contains("failed to connect") || lower.contains("unable to resolve host")
                || lower.contains("no address associated with hostname"))
            return "Could not connect to the server. Check your internet connection and try again.";
        if (lower.contains("timeout") || lower.contains("timed out"))
            return "The request took too long. Please try again.";
        return message.trim();
    }

    private static String apiMessage(ApiError error) {
        int status = error.httpCode();
        String server = error.message() == null ? "" : error.message().trim();
        if (status == 0) return "Could not connect to the server. Check your internet connection and try again.";
        if (status == 401) return "Your session may have expired. Please sign in again.";
        if (status == 403) return server.isBlank()
                ? "You do not currently have permission or an active subscription for this content."
                : server;
        if (status == 404) return server.isBlank() ? "The requested content could not be found." : server;
        if (status == 408 || status == 504) return "The server took too long to respond. Please try again.";
        if (status == 409) return server.isBlank()
                ? "This action conflicts with the latest account or content state. Refresh and try again."
                : server;
        if (status == 422 || status == 400) return server.isBlank()
                ? "Some information is invalid. Check your entries and try again."
                : server;
        if (status == 429) return "Too many requests were made. Please wait a moment and try again.";
        if (status >= 500) return "The server encountered a problem. Your data has not been confirmed as saved. Please try again shortly.";
        return server.isBlank() ? "The request could not be completed (HTTP " + status + ")." : server;
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        for (int i = 0; i < 8 && current != null && current.getCause() != null
                && current.getCause() != current; i++) current = current.getCause();
        return current;
    }
}
