package lark.island.monitor.infrastructure.startup;

import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import lark.island.database.util.DatastoreFactory;
import lark.island.monitor.application.JobRegistrationService;
import lark.island.monitor.infrastructure.config.DatasourceSettings;
import lombok.extern.log4j.Log4j2;

/** 启动入口：初始化数据源并注册全部监控任务。 */
@ApplicationScoped
@Log4j2
public class MonitorStartupListener {
    private final JobRegistrationService registrationService;

    @Inject
    public MonitorStartupListener(JobRegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    void onStart(@Observes StartupEvent ev) {
        log.info("Init App: {}", ev.toString());
        DatasourceSettings settings = DatasourceSettings.load();
        DatastoreFactory.init(settings.connectionUrl(), settings.userId(), settings.password(), settings.driverClass());
        registrationService.registerAll();
    }
}
