package org.opendatamesh.platform.pp.registry.old.v1.policyservice;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.opendatamesh.dpds.model.DataProductVersionDPDS;
import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.dpds.utils.ObjectMapperFactory;
import org.opendatamesh.platform.pp.registry.client.notification.NotificationClient;
import org.opendatamesh.platform.pp.registry.old.v1.registryservice.RegistryV1OldDescriptorParser;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.EventTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.notification.NotificationDispatchRes;
import org.opendatamesh.platform.pp.registry.utils.usecases.NotificationEventHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

class NotificationEventHandlerDpvPublicationRequested implements NotificationEventHandler {
    private static final EventTypeRes SUPPORTED_EVENT = EventTypeRes.DATA_PRODUCT_VERSION_PUBLICATION_REQUESTED;

    private final ObjectMapper objectMapper = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    // Old parser output is serialized as in the /validate/report path: DPDS 1.x mapper (NON_NULL, FAIL_ON_UNKNOWN_PROPERTIES=false)
    private final ObjectMapper stateObjectMapper = ObjectMapperFactory.JSON_MAPPER;
    private final Logger log = LoggerFactory.getLogger(this.getClass());

    private final NotificationClient notificationClient;
    private final PolicyClientV1 policyClient;
    private final String descriptorParserVersion;
    private final IdentifierStrategy identifierStrategy;

    public NotificationEventHandlerDpvPublicationRequested(NotificationClient notificationClient, PolicyClientV1 policyClient,
                                                           String descriptorParserVersion, IdentifierStrategy identifierStrategy) {
        this.notificationClient = notificationClient;
        this.policyClient = policyClient;
        this.descriptorParserVersion = descriptorParserVersion;
        this.identifierStrategy = identifierStrategy;
    }

    @Override
    public boolean supportsEventType(EventTypeRes eventType) {
        return SUPPORTED_EVENT.equals(eventType);
    }

    @Override
    public void handleEvent(NotificationDispatchRes.NotificationDispatchEventRes event) {
        EventReceivedDataProductVersionPublicationRequested dataProductVersionPublishEvent = objectMapper.convertValue(event, EventReceivedDataProductVersionPublicationRequested.class);

        PolicyResValidationResponse validationResponse;
        try {
            String dataProductId = extractDataProductId(dataProductVersionPublishEvent);
            PolicyResPolicyEvaluationRequest evaluationRequest = buildPolicyEvaluationRequestResource(dataProductVersionPublishEvent, dataProductId);
            validationResponse = policyClient.validateInput(evaluationRequest, true);
            if (validationResponse == null) {
                throw new IllegalStateException("Empty response from Policy Service");
            }
        } catch (RuntimeException e) {
            // Failing to evaluate the policies, rejecting the data product version
            log.warn("Policy evaluation failed for data product version publication (event sequenceId={}), notifying as rejected: {}",
                    event.getSequenceId(), e.getMessage(), e);
            EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes sourceDataProductVersion =
                    dataProductVersionPublishEvent.getEventContent().getDataProductVersion();
            EventEmittedDataProductVersionPublicationRejected rejectEvent = buildRejectEvent(event.getSequenceId(), sourceDataProductVersion);
            notificationClient.notifyEvent(objectMapper.valueToTree(rejectEvent));
            return;
        }

        // Outside the evaluation try: a failure while emitting the outcome must fail the notification, not reject the version
        Object responseEvent = validationResponseToEvent(validationResponse, dataProductVersionPublishEvent, event.getSequenceId());
        notificationClient.notifyEvent(responseEvent);
    }


    private Object validationResponseToEvent(PolicyResValidationResponse validationResponse,
                                             EventReceivedDataProductVersionPublicationRequested originalEvent,
                                             Long sequenceId) {
        // Build typed event object based on validation result
        EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes sourceDataProductVersion =
                originalEvent.getEventContent().getDataProductVersion();

        // Check if any blocking policies failed
        boolean hasBlockingPolicyFailure = hasBlockingPolicyFailure(validationResponse);

        if (!hasBlockingPolicyFailure) {
            return objectMapper.valueToTree(buildApproveEvent(sequenceId, sourceDataProductVersion));
        } else {
            return objectMapper.valueToTree(buildRejectEvent(sequenceId, sourceDataProductVersion));
        }
    }

    private EventEmittedDataProductVersionPublicationRejected buildRejectEvent(Long sequenceId, EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes sourceDataProductVersion) {
        EventEmittedDataProductVersionPublicationRejected rejectedEvent = new EventEmittedDataProductVersionPublicationRejected();
        rejectedEvent.setSequenceId(sequenceId);
        rejectedEvent.setResourceIdentifier(sourceDataProductVersion.getUuid());

        EventEmittedDataProductVersionPublicationRejected.EventContent eventContent =
                new EventEmittedDataProductVersionPublicationRejected.EventContent();
        eventContent.setDataProductVersion(copyToRejectedDataProductVersion(sourceDataProductVersion));
        rejectedEvent.setEventContent(eventContent);

        return rejectedEvent;
    }

    private EventEmittedDataProductVersionPublicationApproved buildApproveEvent(Long sequenceId, EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes sourceDataProductVersion) {
        EventEmittedDataProductVersionPublicationApproved approvedEvent = new EventEmittedDataProductVersionPublicationApproved();
        approvedEvent.setSequenceId(sequenceId);
        approvedEvent.setResourceIdentifier(sourceDataProductVersion.getUuid());

        EventEmittedDataProductVersionPublicationApproved.EventContent eventContent =
                new EventEmittedDataProductVersionPublicationApproved.EventContent();
        eventContent.setDataProductVersion(copyToApprovedDataProductVersion(sourceDataProductVersion));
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
    /*
     *  This function mimics how the Registry V1 builds the event of DATA_PRODUCT_VERSION_CREATION
     *  To do this, it uses the old Data Product Descriptor parser which has some side effects during parsing,
     *  but they must be maintained to avoid breaking OPA policies built on top of its output
     * */

    private PolicyResPolicyEvaluationRequest buildPolicyEvaluationRequestResource(EventReceivedDataProductVersionPublicationRequested event, String dataProductId) {
        PolicyResPolicyEvaluationRequest evaluationRequest = new PolicyResPolicyEvaluationRequest();
        evaluationRequest.setEvent(PolicyResPolicyEvaluationRequest.EventType.DATA_PRODUCT_VERSION_CREATION);
        evaluationRequest.setResourceType(PolicyResPolicyEvaluationRequest.ResourceType.DATA_PRODUCT_DESCRIPTOR);
        evaluationRequest.setDataProductId(dataProductId);

        evaluationRequest.setDataProductVersion(event.getEventContent().getDataProductVersion().getVersionNumber());

        JsonNode newDescriptorJson = event.getEventContent().getDataProductVersion().getContent();
        JsonNode oldDescriptorJson = Optional.ofNullable(event.getEventContent().getPreviousDataProductVersion())
                .map(EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes::getContent)
                .orElse(null);

        // Pass descriptor as-is (no old 1.x parser); policy service receives the content as stored
        JsonNode oldState = oldDescriptorJson != null ? wrapDescriptorAsState(oldDescriptorJson) : null;
        JsonNode newState = wrapDescriptorAsState(newDescriptorJson);
        evaluationRequest.setCurrentState(oldState);
        evaluationRequest.setAfterState(newState);

        if (RegistryV1OldDescriptorParser.isOldParserVersion(descriptorParserVersion)) {
            try {
                log.info("Trying using old 1.x parser for backward compatibility with existing policies");
                DataProductVersionDPDS newDpds = parseDataProductVersionDPDS(newDescriptorJson);
                DataProductVersionDPDS oldDpds = oldDescriptorJson != null ? parseDataProductVersionDPDS(oldDescriptorJson) : null;

                oldState = oldDpds != null ? stateObjectMapper.valueToTree(new RegistryV1DataProductVersionEventState(oldDpds)) : null;
                newState = stateObjectMapper.valueToTree(new RegistryV1DataProductVersionEventState(newDpds));

                if (oldState != null) {
                    fixDpdsVersionFieldName(oldState);
                }
                fixDpdsVersionFieldName(newState);

                evaluationRequest.setCurrentState(oldState);
                evaluationRequest.setAfterState(newState);
            } catch (Exception e) {
                log.warn("Failed to parse Data Product Descriptor with old parser: {}, keeping original format.", e.getMessage(), e);
            }
        }

        return evaluationRequest;
    }

    /**
     * Wraps the raw descriptor JSON in the state shape expected by the policy service (dataProductVersion key).
     */
    private JsonNode wrapDescriptorAsState(JsonNode descriptorJson) {
        ObjectNode state = objectMapper.createObjectNode();
        state.set("dataProductVersion", descriptorJson.isNull() ? descriptorJson : descriptorJson.deepCopy());
        return state;
    }

    private void fixDpdsVersionFieldName(JsonNode eventStateTree) {
        if (eventStateTree != null && eventStateTree.has("dataProductVersion")
                && eventStateTree.get("dataProductVersion").has("info")
                && eventStateTree.get("dataProductVersion").get("info").has("versionNumber")) {
            JsonNode versionNumberNode = eventStateTree.get("dataProductVersion").get("info").get("versionNumber");
            ((ObjectNode) eventStateTree.get("dataProductVersion").get("info")).remove("versionNumber");
            ((ObjectNode) eventStateTree.get("dataProductVersion").get("info")).set("version", versionNumberNode);
        }
    }

    private DataProductVersionDPDS parseDataProductVersionDPDS(JsonNode descriptorJson) {
        return RegistryV1OldDescriptorParser.parse(descriptorJson, identifierStrategy);
    }

    private String extractDataProductId(EventReceivedDataProductVersionPublicationRequested event) {
        //P.A.!! Policy result are expected to reference Data Product using OLD identifier (generated from fqn)
        return identifierStrategy.getId(event.getEventContent().getDataProductVersion().getDataProduct().getFqn());
    }

    private EventEmittedDataProductVersionPublicationApproved.DataProductVersionRes copyToApprovedDataProductVersion(
            EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes source) {
        EventEmittedDataProductVersionPublicationApproved.DataProductVersionRes target =
                new EventEmittedDataProductVersionPublicationApproved.DataProductVersionRes();
        target.setUuid(source.getUuid());
        target.setTag(source.getTag());

        if (source.getDataProduct() != null) {
            EventEmittedDataProductVersionPublicationApproved.DataProductRes targetDataProduct =
                    new EventEmittedDataProductVersionPublicationApproved.DataProductRes();
            targetDataProduct.setUuid(source.getDataProduct().getUuid());
            targetDataProduct.setFqn(source.getDataProduct().getFqn());
            target.setDataProduct(targetDataProduct);
        }

        return target;
    }

    private EventEmittedDataProductVersionPublicationRejected.DataProductVersionRes copyToRejectedDataProductVersion(
            EventReceivedDataProductVersionPublicationRequested.DataProductVersionRes source) {
        EventEmittedDataProductVersionPublicationRejected.DataProductVersionRes target =
                new EventEmittedDataProductVersionPublicationRejected.DataProductVersionRes();
        target.setUuid(source.getUuid());
        target.setTag(source.getTag());

        if (source.getDataProduct() != null) {
            EventEmittedDataProductVersionPublicationRejected.DataProductRes targetDataProduct =
                    new EventEmittedDataProductVersionPublicationRejected.DataProductRes();
            targetDataProduct.setUuid(source.getDataProduct().getUuid());
            targetDataProduct.setFqn(source.getDataProduct().getFqn());
            target.setDataProduct(targetDataProduct);
        }

        return target;
    }

    public static class RegistryV1DataProductVersionEventState {
        private DataProductVersionDPDS dataProductVersion;

        public RegistryV1DataProductVersionEventState() {
        }

        public RegistryV1DataProductVersionEventState(DataProductVersionDPDS dataProductVersion) {
            this.dataProductVersion = dataProductVersion;
        }

        public DataProductVersionDPDS getDataProductVersion() {
            return dataProductVersion;
        }

        public void setDataProductVersion(DataProductVersionDPDS dataProductVersion) {
            this.dataProductVersion = dataProductVersion;
        }
    }
}
