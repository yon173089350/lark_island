package lark.island.api.application;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Instance;
import jakarta.enterprise.inject.literal.NamedLiteral;
import jakarta.inject.Inject;
import lark.island.api.application.port.RequestHandler;

import java.util.Map;

/** 应用服务：按 reqId 路由到对应的请求处理器（CDI bean 命名约定为 {@code <reqId>Service}）。 */
@ApplicationScoped
public class ApiRequestDispatcher {
    private static final String HANDLER_SUFFIX = "Service";

    private final Instance<RequestHandler> handlers;

    @Inject
    public ApiRequestDispatcher(Instance<RequestHandler> handlers) {
        this.handlers = handlers;
    }

    public Object dispatch(String requestId, Map<String, String> headers, Object request) {
        return handlers.select(NamedLiteral.of(requestId + HANDLER_SUFFIX))
                .get()
                .handle(headers, request);
    }
}
