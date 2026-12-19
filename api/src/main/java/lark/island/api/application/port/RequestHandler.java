package lark.island.api.application.port;

import java.util.Map;

/**
 * 请求处理器端口。
 * <p>
 * 每个实现都以 CDI bean 名注册，命名约定为 {@code <reqId>Service}，由 {@code ApiRequestDispatcher} 按 reqId 路由。
 */
public interface RequestHandler {

    /**
     * 处理一次请求。
     *
     * @param headers 请求头（单值化）
     * @param request 请求体
     * @return 响应上下文
     */
    Object handle(Map<String, String> headers, Object request);
}
