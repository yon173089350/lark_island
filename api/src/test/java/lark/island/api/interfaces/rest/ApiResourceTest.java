package lark.island.api.interfaces.rest;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MultivaluedHashMap;
import jakarta.ws.rs.core.Response;
import lark.island.api.application.ApiRequestDispatcher;
import lark.island.api.interfaces.rest.dto.ApiResp;
import org.junit.jupiter.api.*;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class ApiResourceTest {

    @Mock
    private ApiRequestDispatcher dispatcher;

    @Mock
    private HttpHeaders httpHeaders;

    @InjectMocks
    private ApiResource apiResource;

    AutoCloseable autoCloseable;

    @BeforeEach
    void setUp() {
        autoCloseable = MockitoAnnotations.openMocks(this);
    }

    @AfterEach
    void setDown() throws Exception {
        autoCloseable.close();
    }

    @Test
    void reqHandle_validRequest_returnsOkResponse() {
        when(dispatcher.dispatch(eq("dashboard"), any(), any())).thenReturn(Map.of("key", "value"));

        MultivaluedHashMap<String, String> map = new MultivaluedHashMap<>();
        map.putSingle("header", "value");
        when(httpHeaders.getRequestHeaders()).thenReturn(map);

        try (Response response = apiResource.reqHandle("dashboard", httpHeaders, new Object())) {
            assertEquals(Response.Status.OK.getStatusCode(), response.getStatus());
            ApiResp resp = (ApiResp) response.getEntity();
            assertEquals(Date.class, resp.getTimestamp().getClass());
            assertEquals("value", ((Map<?, ?>) resp.getContext()).get("key"));
        }
    }

    @Test
    void reqHandle_invalidRequest_returnsBadRequestResponse() {
        when(dispatcher.dispatch(any(), any(), any())).thenThrow(new RuntimeException("Service not found"));

        MultivaluedHashMap<String, String> map = new MultivaluedHashMap<>();
        map.putSingle("header", "value");
        when(httpHeaders.getRequestHeaders()).thenReturn(map);

        try (Response response = apiResource.reqHandle("invalidReqId", httpHeaders, new Object())) {
            assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
            ApiResp resp = (ApiResp) response.getEntity();
            assertEquals("Service not found", resp.getError());
        }
    }
}
