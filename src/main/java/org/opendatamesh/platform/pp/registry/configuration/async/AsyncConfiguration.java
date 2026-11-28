package org.opendatamesh.platform.pp.registry.configuration.async;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Async} (e.g. observer notification processing) and {@code @Scheduled}
 * (e.g. the idle HTTP connection monitor) support.
 * <p>
 * Async methods run on Spring Boot's auto-configured {@code applicationTaskExecutor}, bounded through the
 * {@code spring.task.execution.*} properties in application.yml; scheduled methods run on the auto-configured
 * {@code taskScheduler} ({@code spring.task.scheduling.*}).
 */
@Configuration
@EnableAsync
@EnableScheduling
public class AsyncConfiguration {
}
