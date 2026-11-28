package org.opendatamesh.platform.pp.registry.configuration.async;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks that @Async and @Scheduled are active with the executor settings from application.yml.
 */
class AsyncConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class, TaskSchedulingAutoConfiguration.class))
            .withUserConfiguration(AsyncConfiguration.class)
            .withBean(AsyncProbe.class)
            .withBean(ScheduledProbe.class);

    @Test
    void whenAsyncMethodIsCalledThenItRunsOnTheBoundedApplicationExecutor() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            String callerThread = Thread.currentThread().getName();

            String asyncThread = context.getBean(AsyncProbe.class).currentThreadName().get(10, TimeUnit.SECONDS);

            assertThat(asyncThread).isNotEqualTo(callerThread).startsWith("registry-async-");
            ThreadPoolTaskExecutor executor = context.getBean("applicationTaskExecutor", ThreadPoolTaskExecutor.class);
            assertThat(executor.getMaxPoolSize()).isEqualTo(16);
            assertThat(executor.getQueueCapacity()).isEqualTo(500);
        });
    }

    @Test
    void whenScheduledMethodIsDeclaredThenItRuns() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ScheduledProbe.class).latch.await(10, TimeUnit.SECONDS)).isTrue();
        });
    }

    static class AsyncProbe {
        @Async
        public CompletableFuture<String> currentThreadName() {
            return CompletableFuture.completedFuture(Thread.currentThread().getName());
        }
    }

    static class ScheduledProbe {
        final CountDownLatch latch = new CountDownLatch(1);

        @Scheduled(fixedDelay = 50)
        public void tick() {
            latch.countDown();
        }
    }
}
