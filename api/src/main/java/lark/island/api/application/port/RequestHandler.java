package lark.island.api.application.port;

import java.util.Map;

/**
 * Request handler port.
 * <p>
 * Each implementation is registered under a CDI bean name following the {@code <reqId>Service} convention
 * and is routed by {@code ApiRequestDispatcher} based on the reqId.
 */
public interface RequestHandler {

    /**
     * Handles a single request.
     *
     * @param headers request headers (single-valued)
     * @param request request body
     * @return response context
     */
    Object handle(Map<String, String> headers, Object request);
}
