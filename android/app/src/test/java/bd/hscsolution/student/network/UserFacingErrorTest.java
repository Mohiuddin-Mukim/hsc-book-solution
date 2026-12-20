package bd.hscsolution.student.network;

import org.junit.Test;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import static org.junit.Assert.assertTrue;

public class UserFacingErrorTest {
    @Test public void unknownHostGetsConnectionGuidance() {
        String message = UserFacingError.message(new UnknownHostException("api.example.test"));
        assertTrue(message.toLowerCase().contains("server address"));
        assertTrue(message.toLowerCase().contains("internet"));
    }

    @Test public void connectionRefusedGetsServerGuidance() {
        String message = UserFacingError.message(new ConnectException("Connection refused"));
        assertTrue(message.toLowerCase().contains("could not connect"));
        assertTrue(message.toLowerCase().contains("server"));
    }

    @Test public void timeoutGetsRetryGuidance() {
        String message = UserFacingError.message(new SocketTimeoutException("timeout"));
        assertTrue(message.toLowerCase().contains("too long"));
        assertTrue(message.toLowerCase().contains("try again"));
    }

    @Test public void serverFailureDoesNotExposeInternalServerMessage() {
        String message = UserFacingError.message(new ApiException(
                new ApiError(500, "INTERNAL_ERROR", "org.postgresql.SQLException: connection reset")));
        assertTrue(message.toLowerCase().contains("server encountered a problem"));
        assertTrue(!message.contains("SQLException"));
    }
}
