package lark.island.api.application.handler;

import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNull;

class DashboardRequestHandlerTest {

    private final DashboardRequestHandler handler = new DashboardRequestHandler();

    @Test
    void handle_withValidHeadersAndRequest_returnsNull() {
        Map<String, String> reqHdr = Map.of("key", "value");
        Object req = new Object();

        Object result = handler.handle(reqHdr, req);

        assertNull(result);
    }

    @Test
    void handle_withEmptyHeaders_returnsNull() {
        Map<String, String> reqHdr = Collections.emptyMap();
        Object req = new Object();

        Object result = handler.handle(reqHdr, req);

        assertNull(result);
    }

    @Test
    void handle_withNullHeaders_returnsNull() {
        Map<String, String> reqHdr = null;
        Object req = new Object();

        Object result = handler.handle(reqHdr, req);

        assertNull(result);
    }

    @Test
    void handle_withNullRequest_returnsNull() {
        Map<String, String> reqHdr = Map.of("key", "value");
        Object req = null;

        Object result = handler.handle(reqHdr, req);

        assertNull(result);
    }

    @Test
    void handle_withNullHeadersAndRequest_returnsNull() {
        Map<String, String> reqHdr = null;
        Object req = null;

        Object result = handler.handle(reqHdr, req);

        assertNull(result);
    }
}
