package org.opendatamesh.platform.pp.registry.observer;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.client.notification.NotificationClient;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.EventTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.notification.NotificationDispatchRes;
import org.opendatamesh.platform.pp.registry.utils.usecases.NotificationEventHandler;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ObserverServiceTest {

    private static final Long NOTIFICATION_ID = 42L;

    @Mock
    private NotificationClient notificationClient;

    @Mock
    private NotificationEventHandler handler;

    private ObserverService observerService;

    @BeforeEach
    void setUp() {
        observerService = new ObserverService();
        ReflectionTestUtils.setField(observerService, "notificationEventHandlers", List.of(handler));
        ReflectionTestUtils.setField(observerService, "notificationClient", notificationClient);
        lenient().when(handler.supportsEventType(EventTypeRes.DATA_PRODUCT_INITIALIZATION_APPROVED)).thenReturn(true);
    }

    @Test
    void whenHandlerSucceedsThenSuccessIsReported() {
        observerService.processNotification(notification());

        verify(handler).handleEvent(any());
        verify(notificationClient).processingSuccess(NOTIFICATION_ID);
        verify(notificationClient, never()).processingFailure(any());
    }

    @Test
    void whenReportingSuccessFailsThenNotificationIsNotMarkedAsFailed() {
        doThrow(new RuntimeException("notification service unavailable"))
                .when(notificationClient).processingSuccess(NOTIFICATION_ID);

        assertThatCode(() -> observerService.processNotification(notification())).doesNotThrowAnyException();

        verify(handler).handleEvent(any());
        verify(notificationClient).processingSuccess(NOTIFICATION_ID);
        verify(notificationClient, never()).processingFailure(any());
    }

    @Test
    void whenHandlerFailsThenFailureIsReported() {
        doThrow(new BadRequestException("invalid state")).when(handler).handleEvent(any());

        observerService.processNotification(notification());

        verify(notificationClient).processingFailure(NOTIFICATION_ID);
        verify(notificationClient, never()).processingSuccess(any());
    }

    @Test
    void whenHandlerFailsWithUnexpectedErrorThenFailureIsReported() {
        doThrow(new IllegalStateException("boom")).when(handler).handleEvent(any());

        observerService.processNotification(notification());

        verify(notificationClient).processingFailure(NOTIFICATION_ID);
        verify(notificationClient, never()).processingSuccess(any());
    }

    @Test
    void whenReportingFailureFailsThenExceptionDoesNotEscape() {
        doThrow(new IllegalStateException("boom")).when(handler).handleEvent(any());
        doThrow(new RuntimeException("notification service unavailable"))
                .when(notificationClient).processingFailure(NOTIFICATION_ID);

        assertThatCode(() -> observerService.processNotification(notification())).doesNotThrowAnyException();

        verify(notificationClient).processingFailure(NOTIFICATION_ID);
        verify(notificationClient, never()).processingSuccess(any());
    }

    private NotificationDispatchRes notification() {
        NotificationDispatchRes.NotificationDispatchEventRes event = new NotificationDispatchRes.NotificationDispatchEventRes();
        event.setType(EventTypeRes.DATA_PRODUCT_INITIALIZATION_APPROVED.name());
        NotificationDispatchRes notification = new NotificationDispatchRes();
        notification.setSequenceId(NOTIFICATION_ID);
        notification.setEvent(event);
        return notification;
    }
}
