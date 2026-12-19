package lark.island.monitor.infrastructure.config;

import org.eclipse.microprofile.config.ConfigProvider;

/**
 * 数据源连接参数。
 * <p>
 * 优先读取 Quarkus 配置（application.yaml / 环境变量 LARK_DB_*），缺失或为空时回退到 JVM 系统属性
 * （-DconnectionURL=... -DuserId=... -Dpassword=... -DdriverClass=...）。
 */
public record DatasourceSettings(String connectionUrl, String userId, String password, String driverClass) {

    public static DatasourceSettings load() {
        return new DatasourceSettings(
                configValue("lark.datasource.connection-url", "connectionURL"),
                configValue("lark.datasource.user-id", "userId"),
                configValue("lark.datasource.password", "password"),
                configValue("lark.datasource.driver-class", "driverClass"));
    }

    private static String configValue(String configKey, String systemProperty) {
        return ConfigProvider.getConfig().getOptionalValue(configKey, String.class)
                .filter(value -> !value.isBlank())
                .orElseGet(() -> System.getProperty(systemProperty));
    }
}
