package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.approve;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.opendatamesh.platform.pp.registry.dataproductversion.entities.DataProductVersion;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.events.received.ReceivedEventDataProductVersionApprovedRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.EventTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.notification.NotificationDispatchRes.NotificationDispatchEventRes;
import org.opendatamesh.platform.pp.registry.utils.usecases.NotificationEventHandler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class DataProductVersionApprovedNotificationEventHandler implements NotificationEventHandler {

    @Autowired
    private DataProductVersionApproverFactory dataProductVersionApproverFactory;

    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    @Override
    public boolean supportsEventType(EventTypeRes eventType) {
        return eventType.equals(EventTypeRes.DATA_PRODUCT_VERSION_PUBLICATION_APPROVED);
    }

    @Override
    public void handleEvent(NotificationDispatchEventRes event) {
        String uuid = getUuidFromEvent(event);
        DataProductVersion dataProductVersion = new DataProductVersion();
        dataProductVersion.setUuid(uuid);
        DataProductVersionApproveCommand command = new DataProductVersionApproveCommand(dataProductVersion);
        DataProductVersionApprovePresenter presenter = dataProductVersionResult -> {
            // No-op: we don't need to return anything for approve
        };
        dataProductVersionApproverFactory.buildDataProductVersionApprover(command, presenter).execute();
    }

    private String getUuidFromEvent(NotificationDispatchEventRes event) {
        ReceivedEventDataProductVersionApprovedRes typedEvent;
        try {
            typedEvent = objectMapper.convertValue(event, ReceivedEventDataProductVersionApprovedRes.class);
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Failed to convert event from JSON to resource ReceivedEventDataProductVersionApprovedRes: " + e.getMessage(), e);
        }

        if (typedEvent == null) {
            throw new BadRequestException("Event conversion resulted in null");
        }

        if (typedEvent.getEventContent() == null) {
            throw new BadRequestException("Missing 'eventContent' field in event");
        }

        ReceivedEventDataProductVersionApprovedRes.DataProductVersion dataProductVersion = typedEvent.getEventContent().getDataProductVersion();
        if (dataProductVersion == null) {
            throw new BadRequestException("Missing 'dataProductVersion' field in event content");
        }

        if (dataProductVersion.getUuid() == null) {
            throw new BadRequestException("Missing 'uuid' field in data product version");
        }

        return dataProductVersion.getUuid();
    }
}

