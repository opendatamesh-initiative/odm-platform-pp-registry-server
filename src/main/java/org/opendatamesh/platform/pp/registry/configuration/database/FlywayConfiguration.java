package org.opendatamesh.platform.pp.registry.configuration.database;

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.flyway.FlywayProperties;
import org.springframework.boot.autoconfigure.orm.jpa.EntityManagerFactoryDependsOnPostProcessor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.DatabaseDriver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.sql.SQLException;

/**
 * Defines the application's own Flyway bean (which replaces Spring Boot's Flyway auto-configuration), honouring
 * {@code spring.flyway.enabled}, {@code spring.flyway.baseline-on-migrate} and {@code spring.flyway.locations}.
 * A {@code {vendor}} placeholder in the locations is replaced with the detected database vendor.
 */
@Configuration
@EnableConfigurationProperties(FlywayProperties.class)
public class FlywayConfiguration {
    private Logger logger = LoggerFactory.getLogger(getClass());

    static final String VENDOR_PLACEHOLDER = "{vendor}";

    @Autowired
    private DataSource dataSource;

    @Autowired
    private FlywayProperties flywayProperties;

    @Value("${spring.jpa.properties.hibernate.default_schema}")
    private String defaultSchema;

    /**
     * Makes sure migrations have run before the JPA EntityManagerFactory starts (and validates the schema).
     */
    @Bean
    public static EntityManagerFactoryDependsOnPostProcessor entityManagerFactoryDependsOnFlyway() {
        return new EntityManagerFactoryDependsOnPostProcessor("flyway");
    }

    @Bean
    public Flyway flyway() {
        logger.info("Initializing Flyway with schema: {}", defaultSchema);
        if (!defaultSchema.toLowerCase().equals(defaultSchema)) {
            throw new IllegalStateException("Default schema must contain lower cases only.");
        }

        String vendor = readVendor();
        String[] locations = flywayProperties.getLocations().stream()
                .map(location -> location.replace(VENDOR_PLACEHOLDER, vendor))
                .toArray(String[]::new);

        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .schemas(defaultSchema)
                .locations(locations)
                .baselineOnMigrate(flywayProperties.isBaselineOnMigrate())
                .load();
        if (flywayProperties.isEnabled()) {
            flyway.migrate();
        } else {
            logger.warn("Flyway migrations are disabled (spring.flyway.enabled=false).");
        }
        return flyway;
    }

    private String readVendor() {
        try (var connection = dataSource.getConnection()) {
            DatabaseDriver vendor = DatabaseDriver.fromJdbcUrl(connection.getMetaData().getURL());
            if (vendor == DatabaseDriver.H2) {
                return DatabaseDriver.POSTGRESQL.name().toLowerCase();
            }
            if (vendor != DatabaseDriver.UNKNOWN) {
                return vendor.name().toLowerCase();
            }
            logger.warn("Unrecognized vendor. Using default: {}", DatabaseDriver.POSTGRESQL);
            return DatabaseDriver.POSTGRESQL.name().toLowerCase();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to determine database vendor", e);
        }
    }
}
