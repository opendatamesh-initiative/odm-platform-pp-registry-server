package org.opendatamesh.platform.pp.registry.old.v1.policyservice;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.opendatamesh.dpds.parser.IdentifierStrategy;
import org.opendatamesh.dpds.parser.IdentifierStrategyFactory;
import org.opendatamesh.platform.pp.registry.client.notification.NotificationClient;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.notification.NotificationDispatchRes;

import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationEventHandlerDpInitializationRequestedTest {

    private static final String DATA_PRODUCT_FQN = "urn:dpds:qualityDemo:dataproducts:test1";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final IdentifierStrategy identifierStrategy = IdentifierStrategyFactory.getDefault("org.example");
    private NotificationClient notificationClient;
    private PolicyClientV1 policyClient;
    private NotificationEventHandlerDpInitializationRequested handler;

    @BeforeEach
    void setUp() {
        notificationClient = mock(NotificationClient.class);
        policyClient = mock(PolicyClientV1.class);
        handler = new NotificationEventHandlerDpInitializationRequested(notificationClient, policyClient, identifierStrategy);
    }

    /*
    Scenario: an evaluation failure that is not a client error (e.g. a mapping error) rejects the data product
      Given the event has no fully qualified name, so the policy request cannot be built
      When the initialization requested event is handled
      Then a DATA_PRODUCT_INITIALIZATION_REJECTED event is emitted instead of leaving the data product pending
    */
    @Test
    void whenPolicyRequestCannotBeBuiltThenRejectedEventIsEmitted() {
        handler.handleEvent(initializationRequestedEvent(null, "description"));

        verify(policyClient, never()).validateInput(any(), anyBoolean());
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(1)).notifyEvent(eventCaptor.capture());
        JsonNode emitted = objectMapper.valueToTree(eventCaptor.getValue());
        assertThat(emitted.path("type").asText()).isEqualTo("DATA_PRODUCT_INITIALIZATION_REJECTED");
        assertThat(emitted.path("resourceIdentifier").asText()).isEqualTo("dp-uuid");
    }

    /*
    Scenario: an unexpected runtime exception from the policy client rejects the data product
    */
    @Test
    void whenPolicyClientThrowsRuntimeExceptionThenRejectedEventIsEmitted() {
        when(policyClient.validateInput(any(), eq(true))).thenThrow(new IllegalStateException("unexpected"));

        handler.handleEvent(initializationRequestedEvent(DATA_PRODUCT_FQN, "description"));

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(1)).notifyEvent(eventCaptor.capture());
        assertThat(objectMapper.valueToTree(eventCaptor.getValue()).path("type").asText())
                .isEqualTo("DATA_PRODUCT_INITIALIZATION_REJECTED");
    }

    /*
    Scenario: a failure while emitting the APPROVED event is not turned into a rejection
    */
    @Test
    void whenEmittingApprovedEventFailsThenExceptionPropagatesAndNoRejectedEventIsEmitted() {
        when(policyClient.validateInput(any(), eq(true))).thenReturn(successfulValidation());
        doThrow(new IllegalStateException("notification service unavailable")).when(notificationClient).notifyEvent(any());

        assertThatThrownBy(() -> handler.handleEvent(initializationRequestedEvent(DATA_PRODUCT_FQN, "description")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("notification service unavailable");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(1)).notifyEvent(eventCaptor.capture());
        assertThat(objectMapper.valueToTree(eventCaptor.getValue()).path("type").asText())
                .isEqualTo("DATA_PRODUCT_INITIALIZATION_APPROVED");
    }

    /*
    Scenario: a missing description is omitted from the policy input (as in /validate/report), not sent as ""
      And the data product id is computed with the configured identifier strategy
    */
    @Test
    void whenDescriptionIsMissingThenItIsOmittedFromThePolicyInput() {
        when(policyClient.validateInput(any(), eq(true))).thenReturn(successfulValidation());

        handler.handleEvent(initializationRequestedEvent(DATA_PRODUCT_FQN, null));

        ArgumentCaptor<PolicyResPolicyEvaluationRequest> requestCaptor = ArgumentCaptor.forClass(PolicyResPolicyEvaluationRequest.class);
        verify(policyClient).validateInput(requestCaptor.capture(), eq(true));
        PolicyResPolicyEvaluationRequest request = requestCaptor.getValue();
        assertThat(request.getDataProductId()).isEqualTo(identifierStrategy.getId(DATA_PRODUCT_FQN));
        JsonNode info = request.getAfterState().path("dataProductVersion").path("info");
        assertThat(info.path("fullyQualifiedName").asText()).isEqualTo(DATA_PRODUCT_FQN);
        assertThat(info.has("description")).isFalse();
        assertThat(info.path("contactPoints").isArray()).isTrue();
    }

    private PolicyResValidationResponse successfulValidation() {
        PolicyResValidationResponse validationResponse = new PolicyResValidationResponse();
        validationResponse.setResult(true);
        validationResponse.setPolicyResults(Collections.emptyList());
        return validationResponse;
    }

    private NotificationDispatchRes.NotificationDispatchEventRes initializationRequestedEvent(String fqn, String description) {
        ObjectNode dataProductNode = objectMapper.createObjectNode();
        dataProductNode.put("uuid", "dp-uuid");
        dataProductNode.put("fqn", fqn);
        dataProductNode.put("domain", "qualityDemo");
        dataProductNode.put("description", description);

        ObjectNode content = objectMapper.createObjectNode();
        content.set("dataProduct", dataProductNode);

        NotificationDispatchRes.NotificationDispatchEventRes event = new NotificationDispatchRes.NotificationDispatchEventRes();
        event.setSequenceId(1L);
        event.setResourceType("DATA_PRODUCT");
        event.setResourceIdentifier("dp-uuid");
        event.setType("DATA_PRODUCT_INITIALIZATION_REQUESTED");
        event.setEventTypeVersion("1.0.0");
        event.setEventContent(content);
        return event;
    }
}
