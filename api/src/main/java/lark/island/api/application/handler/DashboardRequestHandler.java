package lark.island.api.application.handler;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import lark.island.api.application.port.RequestHandler;

import java.util.Map;

/** 仪表盘请求处理器（对应 POST /api/dashboard，暂为占位实现）。 */
@ApplicationScoped
@Named("dashboardService")
public class DashboardRequestHandler implements RequestHandler {
    @Override
    public Object handle(Map<String, String> headers, Object request) {
        return null;
    }
}
