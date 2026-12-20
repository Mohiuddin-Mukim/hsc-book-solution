package bd.hscsolution.student.network;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.ResponseBody;
import retrofit2.Response;

public final class ApiErrorMapper {
    private ApiErrorMapper() {}

    public static ApiException from(Response<?> response) {
        String message = defaultHttpMessage(response.code());
        String code = "HTTP_" + response.code();
        ResponseBody body = response.errorBody();
        if (body != null) {
            try {
                JsonObject o = JsonParser.parseString(body.string()).getAsJsonObject();
                if (o.has("message") && !o.get("message").isJsonNull()) message = o.get("message").getAsString();
                else if (o.has("detail") && !o.get("detail").isJsonNull()) message = o.get("detail").getAsString();
                else if (o.has("title") && !o.get("title").isJsonNull()) message = o.get("title").getAsString();
                if (o.has("code") && !o.get("code").isJsonNull()) code = o.get("code").getAsString();
                else if (o.has("error") && o.get("error").isJsonPrimitive()) code = o.get("error").getAsString();
                if ("Validation failed".equalsIgnoreCase(message) && o.has("details")
                        && o.get("details").isJsonObject()) {
                    com.google.gson.JsonElement fields = o.getAsJsonObject("details").get("fields");
                    if (fields != null && fields.isJsonObject()) {
                        java.util.List<String> problems = new java.util.ArrayList<>();
                        for (java.util.Map.Entry<String, com.google.gson.JsonElement> entry
                                : fields.getAsJsonObject().entrySet()) {
                            if (entry.getValue() != null && !entry.getValue().isJsonNull())
                                problems.add(entry.getKey() + ": " + entry.getValue().getAsString());
                        }
                        if (!problems.isEmpty()) message = String.join("\n", problems);
                    }
                }
            } catch (Exception ignored) {}
        }
        return new ApiException(new ApiError(response.code(), code, message));
    }

    private static String defaultHttpMessage(int status) {
        if (status == 400) return "Some information is invalid. Check your entries and try again.";
        if (status == 401) return "Your session may have expired. Please sign in again.";
        if (status == 403) return "You do not have permission or active access to this content.";
        if (status == 404) return "The requested content could not be found.";
        if (status == 409) return "This action conflicts with the latest content state. Refresh and try again.";
        if (status == 429) return "Too many requests. Please wait and try again.";
        if (status >= 500) return "The server encountered a problem. Please try again shortly.";
        return "The request could not be completed (HTTP " + status + ").";
    }

    public static ApiException network(IOException e) {
        return new ApiException(new ApiError(0, "NETWORK_ERROR", UserFacingError.message(e)));
    }
}
