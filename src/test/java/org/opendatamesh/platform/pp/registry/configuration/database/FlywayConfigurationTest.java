package org.opendatamesh.platform.pp.registry.configuration.database;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.Location;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class FlywayConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withBean(DataSource.class, () -> new DriverManagerDataSource(
                    "jdbc:h2:mem:flyway-config-test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE", "sa", ""))
            .withUserConfiguration(FlywayConfiguration.class)
            .withPropertyValues("spring.jpa.properties.hibernate.default_schema=odm_registry_flyway_test");

    @Test
    void whenFlywayIsDisabledThenNoMigrationRuns() {
        contextRunner
                .withPropertyValues(
                        "spring.flyway.enabled=false",
                        "spring.flyway.locations=classpath:db/migration/{vendor}")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    Flyway flyway = context.getBean(Flyway.class);
                    assertThat(flyway.info().applied()).isEmpty();
                });
    }

    @Test
    void whenSpringFlywayPropertiesAreSetThenTheyAreHonoured() {
        contextRunner
                .withPropertyValues(
                        "spring.flyway.enabled=false",
                        "spring.flyway.baseline-on-migrate=true",
                        "spring.flyway.locations=classpath:db/migration/{vendor},classpath:db/extra")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    Flyway flyway = context.getBean(Flyway.class);
                    assertThat(flyway.getConfiguration().isBaselineOnMigrate()).isTrue();
                    assertThat(Arrays.stream(flyway.getConfiguration().getLocations()).map(Location::getDescriptor))
                            .containsExactlyInAnyOrder("classpath:db/migration/postgresql", "classpath:db/extra");
                    assertThat(flyway.getConfiguration().getSchemas()).containsExactly("odm_registry_flyway_test");
                });
    }

    @Test
    void whenBaselineOnMigrateIsFalseThenItIsHonoured() {
        contextRunner
                .withPropertyValues(
                        "spring.flyway.enabled=false",
                        "spring.flyway.baseline-on-migrate=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(Flyway.class).getConfiguration().isBaselineOnMigrate()).isFalse();
                });
    }
}
