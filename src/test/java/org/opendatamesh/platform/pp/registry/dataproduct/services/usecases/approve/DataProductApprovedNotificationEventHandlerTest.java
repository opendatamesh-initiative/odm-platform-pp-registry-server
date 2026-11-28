package org.opendatamesh.platform.pp.registry.dataproduct.services.usecases.approve;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.notification.NotificationDispatchRes.NotificationDispatchEventRes;
import org.opendatamesh.platform.pp.registry.utils.usecases.UseCase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataProductApprovedNotificationEventHandlerTest {

    @Mock
    private DataProductApproverFactory dataProductApproverFactory;

    @Mock
    private UseCase useCase;

    @InjectMocks
    private DataProductApprovedNotificationEventHandler handler;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void whenEventContainsUnknownPropertiesThenTheyAreIgnoredAndTheDataProductIsApproved() throws Exception {
        // Given - an event carrying fields that the received event resource does not declare
        NotificationDispatchEventRes event = objectMapper.readValue("""
                {
                  "sequenceId": 1,
                  "type": "DATA_PRODUCT_INITIALIZATION_APPROVED",
                  "eventTypeVersion": "2.0.0",
                  "eventContent": {
                    "dataProduct": {
                      "uuid": "dp-uuid",
                      "fqn": "domain:name",
                      "validationState": "PENDING"
                    },
                    "approvedBy": "someone"
                  }
                }
                """, NotificationDispatchEventRes.class);
        when(dataProductApproverFactory.buildDataProductApprover(any(), any())).thenReturn(useCase);

        // When
        handler.handleEvent(event);

        // Then
        ArgumentCaptor<DataProductApproveCommand> commandCaptor = ArgumentCaptor.forClass(DataProductApproveCommand.class);
        verify(dataProductApproverFactory).buildDataProductApprover(commandCaptor.capture(), any());
        assertThat(commandCaptor.getValue().dataProduct().getUuid()).isEqualTo("dp-uuid");
        verify(useCase).execute();
    }
}
