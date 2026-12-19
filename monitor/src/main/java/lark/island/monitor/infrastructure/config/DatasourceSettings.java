package lark.island.monitor.infrastructure.config;

import org.eclipse.microprofile.config.ConfigProvider;

/**
 * Datasource connection settings.
 * <p>
 * Reads Quarkus config first (application.yaml / LARK_DB_* environment variables) and falls back to JVM system
 * properties when a value is missing or blank (-DconnectionURL=... -DuserId=... -Dpassword=... -DdriverClass=...).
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
