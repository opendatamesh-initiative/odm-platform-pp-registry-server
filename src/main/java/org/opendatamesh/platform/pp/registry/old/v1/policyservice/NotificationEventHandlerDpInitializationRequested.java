package org.opendatamesh.platform.pp.registry.old.v1.policyservice;

import java.util.Collections;
import java.util.List;


import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.platform.pp.registry.client.notification.NotificationClient;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.EventTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.notification.NotificationDispatchRes;
import org.opendatamesh.platform.pp.registry.utils.usecases.NotificationEventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

class NotificationEventHandlerDpInitializationRequested implements NotificationEventHandler {
    private static final EventTypeRes SUPPORTED_EVENT = EventTypeRes.DATA_PRODUCT_INITIALIZATION_REQUESTED;
    private final ObjectMapper objectMapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    // Same inclusion as the /validate/report path (DPDS 1.x ObjectMapperFactory): null fields are omitted from the policy input
    private final ObjectMapper stateObjectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .setSerializationInclusion(JsonInclude.Include.NON_NULL);
    private final Logger log = LoggerFactory.getLogger(this.getClass());

    private final NotificationClient notificationClient;
    private final PolicyClientV1 policyClient;
    private final IdentifierStrategy identifierStrategy;

    public NotificationEventHandlerDpInitializationRequested(NotificationClient notificationClient, PolicyClientV1 policyClient,
                                                             IdentifierStrategy identifierStrategy) {
        this.notificationClient = notificationClient;
        this.policyClient = policyClient;
        this.identifierStrategy = identifierStrategy;
    }

    @Override
    public boolean supportsEventType(EventTypeRes eventType) {
        return SUPPORTED_EVENT.equals(eventType);
    }

    @Override
    public void handleEvent(NotificationDispatchRes.NotificationDispatchEventRes event) {
        EventReceivedDataProductInitializationRequested dataProductInitEvent = objectMapper.convertValue(event, EventReceivedDataProductInitializationRequested.class);

        PolicyResValidationResponse validationResponse;
        try {
            String dataProductId = extractDataProductId(dataProductInitEvent);
            PolicyResPolicyEvaluationRequest evaluationRequest = buildPolicyEvaluationRequestResource(dataProductInitEvent, dataProductId);
            validationResponse = policyClient.validateInput(evaluationRequest, true);
            if (validationResponse == null) {
                throw new IllegalStateException("Empty response from Policy Service");
            }
        } catch (RuntimeException e) {
            // Any evaluation failure (policy client, request mapping) rejects the data product instead of leaving it pending
            log.warn("Policy evaluation failed for data product initialization (resource {}), notifying as rejected: {}",
                    event.getResourceIdentifier(), e.getMessage(), e);
            EventEmittedDataProductInitializationRejected rejectEvent = buildRejectEvent(dataProductInitEvent);
            notificationClient.notifyEvent(objectMapper.valueToTree(rejectEvent));
            return;
        }

        // Outside the evaluation try: a failure while emitting the outcome must fail the notification, not reject the product
        Object responseEvent = validationResponseToEvent(validationResponse, dataProductInitEvent);
        notificationClient.notifyEvent(responseEvent);
    }

    private Object validationResponseToEvent(PolicyResValidationResponse validationResponse, EventReceivedDataProductInitializationRequested originalEvent) {
        // Check if any blocking policies failed
        boolean hasBlockingPolicyFailure = hasBlockingPolicyFailure(validationResponse);

        if (!hasBlockingPolicyFailure) {
            return objectMapper.valueToTree(buildApproveEvent(originalEvent));
        } else {
            return objectMapper.valueToTree(buildRejectEvent(originalEvent));
        }
    }

    private EventEmittedDataProductInitializationRejected buildRejectEvent(EventReceivedDataProductInitializationRequested originalEvent) {
        EventEmittedDataProductInitializationRejected rejectedEvent = new EventEmittedDataProductInitializationRejected();
        rejectedEvent.setResourceIdentifier(originalEvent.getResourceIdentifier());

        EventEmittedDataProductInitializationRejected.EventContent eventContent =
                new EventEmittedDataProductInitializationRejected.EventContent();
        EventEmittedDataProductInitializationRejected.DataProductRes dataProduct =
                new EventEmittedDataProductInitializationRejected.DataProductRes();
        dataProduct.setUuid(originalEvent.getEventContent().getDataProduct().getUuid());
        dataProduct.setFqn(originalEvent.getEventContent().getDataProduct().getFqn());
        eventContent.setDataProduct(dataProduct);
        rejectedEvent.setEventContent(eventContent);

        return rejectedEvent;
    }

    private EventEmittedDataProductInitializationApproved buildApproveEvent(EventReceivedDataProductInitializationRequested originalEvent) {
        EventEmittedDataProductInitializationApproved approvedEvent = new EventEmittedDataProductInitializationApproved();
        approvedEvent.setResourceIdentifier(originalEvent.getResourceIdentifier());

        EventEmittedDataProductInitializationApproved.EventContent eventContent =
                new EventEmittedDataProductInitializationApproved.EventContent();
        EventEmittedDataProductInitializationApproved.DataProductRes dataProduct =
                new EventEmittedDataProductInitializationApproved.DataProductRes();
        dataProduct.setUuid(originalEvent.getEventContent().getDataProduct().getUuid());
        dataProduct.setFqn(originalEvent.getEventContent().getDataProduct().getFqn());
        eventContent.setDataProduct(dataProduct);
        approvedEvent.setEventContent(eventContent);

        return approvedEvent;
    }

    private boolean hasBlockingPolicyFailure(PolicyResValidationResponse validationResponse) {
        boolean hasBlockingPolicyFailure = false;
        if (validationResponse.getPolicyResults() != null) {
            for (PolicyResPolicyEvaluationResult policyResult : validationResponse.getPolicyResults()) {
                if (Boolean.FALSE.equals(policyResult.getResult()) &&
                        policyResult.getPolicy() != null &&
                        Boolean.TRUE.equals(policyResult.getPolicy().getBlockingFlag())) {
                    hasBlockingPolicyFailure = true;
                    break;
                }
            }
        }
        return hasBlockingPolicyFailure;
    }

    private PolicyResPolicyEvaluationRequest buildPolicyEvaluationRequestResource(EventReceivedDataProductInitializationRequested event, String dataProductId) {
        PolicyResPolicyEvaluationRequest evaluationRequest = new PolicyResPolicyEvaluationRequest();
        evaluationRequest.setEvent(PolicyResPolicyEvaluationRequest.EventType.DATA_PRODUCT_CREATION);
        evaluationRequest.setResourceType(PolicyResPolicyEvaluationRequest.ResourceType.DATA_PRODUCT_DESCRIPTOR);
        evaluationRequest.setDataProductId(dataProductId);

        RegistryV1DataProductEventState eventState = buildAfterStateDataProductVersion(event.getEventContent().getDataProduct());
        evaluationRequest.setAfterState(stateObjectMapper.valueToTree(eventState));
        evaluationRequest.setCurrentState(null);
        return evaluationRequest;
    }

    /**
     * Builds afterState in policy client event format: { "dataProductVersion": { "info": { "fullyQualifiedName", "description", "domain", "contactPoints": [] }, "tags": [] } }
     * (description omitted when missing)
     */
    private RegistryV1DataProductEventState buildAfterStateDataProductVersion(EventReceivedDataProductInitializationRequested.DataProductRes dataProductV2) {
        RegistryV1DataProductVersionInfo info = new RegistryV1DataProductVersionInfo();
        info.setFullyQualifiedName(dataProductV2.getFqn() != null ? dataProductV2.getFqn() : "");
        // A missing description is omitted (not ""), as in the /validate/report path
        info.setDescription(dataProductV2.getDescription());
        info.setDomain(dataProductV2.getDomain() != null ? dataProductV2.getDomain() : "");
        info.setContactPoints(Collections.emptyList());

        RegistryV1DataProductVersion dataProductVersion = new RegistryV1DataProductVersion();
        dataProductVersion.setInfo(info);
        dataProductVersion.setTags(Collections.emptyList());

        RegistryV1DataProductEventState eventState = new RegistryV1DataProductEventState();
        eventState.setDataProductVersion(dataProductVersion);
        return eventState;
    }

    private String extractDataProductId(EventReceivedDataProductInitializationRequested dataProductInitEvent) {
        //P.A.!! Policy result are expected to reference Data Product using OLD identifier (generated from fqn)
        return identifierStrategy.getId(dataProductInitEvent.getEventContent().getDataProduct().getFqn());
    }

    /**
     * Event state shape for policy client: afterState has dataProductVersion with info and tags.
     */
    public static class RegistryV1DataProductEventState {
        private RegistryV1DataProductVersion dataProductVersion;

        public RegistryV1DataProductVersion getDataProductVersion() {
            return dataProductVersion;
        }

        public void setDataProductVersion(RegistryV1DataProductVersion dataProductVersion) {
            this.dataProductVersion = dataProductVersion;
        }
    }

    public static class RegistryV1DataProductVersion {
        private RegistryV1DataProductVersionInfo info;
        private List<String> tags;

        public RegistryV1DataProductVersionInfo getInfo() {
            return info;
        }

        public void setInfo(RegistryV1DataProductVersionInfo info) {
            this.info = info;
        }

        public List<String> getTags() {
            return tags;
        }

        public void setTags(List<String> tags) {
            this.tags = tags;
        }
    }

    public static class RegistryV1DataProductVersionInfo {
        private String fullyQualifiedName;
        private String description;
        private String domain;
        private List<Object> contactPoints;

        public String getFullyQualifiedName() {
            return fullyQualifiedName;
        }

        public void setFullyQualifiedName(String fullyQualifiedName) {
            this.fullyQualifiedName = fullyQualifiedName;
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description;
        }

        public String getDomain() {
            return domain;
        }

        public void setDomain(String domain) {
            this.domain = domain;
        }

        public List<Object> getContactPoints() {
            return contactPoints;
        }

        public void setContactPoints(List<Object> contactPoints) {
            this.contactPoints = contactPoints;
        }
    }
}
