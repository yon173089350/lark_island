package lark.island.api.application.handler;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import lark.island.api.application.port.RequestHandler;

import java.util.Map;

/** Dashboard request handler (POST /api/dashboard); placeholder implementation for now. */
@ApplicationScoped
@Named("dashboardService")
public class DashboardRequestHandler implements RequestHandler {
    @Override
    public Object handle(Map<String, String> headers, Object request) {
        return null;
    }
}
