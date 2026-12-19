package lark.island.api.application;

import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.literal.NamedLiteral;
import lark.island.api.application.port.RequestHandler;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ApiRequestDispatcherTest {

    @Test
    @SuppressWarnings("unchecked")
    void dispatch_selectsHandlerByReqIdNamingConvention() {
        Instance<RequestHandler> handlers = mock(Instance.class);
        Instance<RequestHandler> selected = mock(Instance.class);
        RequestHandler handler = mock(RequestHandler.class);
        when(handlers.select(NamedLiteral.of("dashboardService"))).thenReturn(selected);
        when(selected.get()).thenReturn(handler);
        when(handler.handle(anyMap(), any())).thenReturn(Map.of("ok", true));

        ApiRequestDispatcher dispatcher = new ApiRequestDispatcher(handlers);
        Object result = dispatcher.dispatch("dashboard", Map.of("header", "value"), new Object());

        assertEquals(Map.of("ok", true), result);
        verify(handler).handle(anyMap(), any());
    }
}
