package gc.cp.jsj.network;

import java.io.IOException;
import java.util.Map;

/** Transport boundary, allowing protocol tests to run without contacting a backend. */
public interface HttpTransport {
    Response execute(String method, String url, Map<String, String> headers, String body) throws IOException;

    final class Response {
        public final int status;
        public final String body;

        public Response(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }
}
