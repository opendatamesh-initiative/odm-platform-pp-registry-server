package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.approve;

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
class DataProductVersionApprovedNotificationEventHandlerTest {

    @Mock
    private DataProductVersionApproverFactory dataProductVersionApproverFactory;

    @Mock
    private UseCase useCase;

    @InjectMocks
    private DataProductVersionApprovedNotificationEventHandler handler;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void whenEventContainsUnknownPropertiesThenTheyAreIgnoredAndTheVersionIsApproved() throws Exception {
        // Given - an event carrying fields that the received event resource does not declare
        NotificationDispatchEventRes event = objectMapper.readValue("""
                {
                  "sequenceId": 1,
                  "type": "DATA_PRODUCT_VERSION_PUBLICATION_APPROVED",
                  "eventTypeVersion": "2.0.0",
                  "eventContent": {
                    "dataProductVersion": {
                      "uuid": "dpv-uuid",
                      "tag": "v1.0.0",
                      "versionNumber": "1.0.0",
                      "dataProduct": { "uuid": "dp-uuid", "fqn": "domain:name", "domain": "domain" }
                    },
                    "approvedBy": "someone"
                  }
                }
                """, NotificationDispatchEventRes.class);
        when(dataProductVersionApproverFactory.buildDataProductVersionApprover(any(), any())).thenReturn(useCase);

        // When
        handler.handleEvent(event);

        // Then
        ArgumentCaptor<DataProductVersionApproveCommand> commandCaptor = ArgumentCaptor.forClass(DataProductVersionApproveCommand.class);
        verify(dataProductVersionApproverFactory).buildDataProductVersionApprover(commandCaptor.capture(), any());
        assertThat(commandCaptor.getValue().dataProductVersion().getUuid()).isEqualTo("dpv-uuid");
        verify(useCase).execute();
    }
}
