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

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class NotificationEventHandlerDpvPublicationRequestedTest {

    private static final String DATA_PRODUCT_FQN = "urn:dpds:qualityDemo:dataproducts:test1:1";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final IdentifierStrategy identifierStrategy = IdentifierStrategyFactory.getDefault("org.example");
    private NotificationClient notificationClient;
    private PolicyClientV1 policyClient;

    @BeforeEach
    void setUp() {
        notificationClient = mock(NotificationClient.class);
        policyClient = mock(PolicyClientV1.class);
    }

    private NotificationEventHandlerDpvPublicationRequested handler(String descriptorParserVersion) {
        return new NotificationEventHandlerDpvPublicationRequested(notificationClient, policyClient, descriptorParserVersion, identifierStrategy);
    }

    /*
    Scenario: a policy evaluation failure (any runtime exception, not only client errors) rejects the data product version
      Given the policy client throws an unexpected runtime exception
      When the publication requested event is handled
      Then a single DATA_PRODUCT_VERSION_PUBLICATION_REJECTED event is emitted
    */
    @Test
    void whenPolicyEvaluationFailsThenRejectedEventIsEmitted() throws IOException {
        when(policyClient.validateInput(any(), eq(true))).thenThrow(new IllegalStateException("unexpected"));

        handler("2").handleEvent(publicationRequestedEvent());

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(1)).notifyEvent(eventCaptor.capture());
        JsonNode emitted = objectMapper.valueToTree(eventCaptor.getValue());
        assertThat(emitted.path("type").asText()).isEqualTo("DATA_PRODUCT_VERSION_PUBLICATION_REJECTED");
        assertThat(emitted.path("resourceIdentifier").asText()).isEqualTo("dpv-uuid");
    }

    /*
    Scenario: an empty policy service response is an evaluation failure
    */
    @Test
    void whenPolicyServiceReturnsNoResponseThenRejectedEventIsEmitted() throws IOException {
        when(policyClient.validateInput(any(), eq(true))).thenReturn(null);

        handler("2").handleEvent(publicationRequestedEvent());

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(1)).notifyEvent(eventCaptor.capture());
        assertThat(objectMapper.valueToTree(eventCaptor.getValue()).path("type").asText())
                .isEqualTo("DATA_PRODUCT_VERSION_PUBLICATION_REJECTED");
    }

    /*
    Scenario: a failure while emitting the APPROVED event is not turned into a rejection
      Given the policies pass
      And the notification client fails when the APPROVED event is emitted
      When the publication requested event is handled
      Then the exception propagates (the notification is marked as failed)
      And no REJECTED event is emitted
    */
    @Test
    void whenEmittingApprovedEventFailsThenExceptionPropagatesAndNoRejectedEventIsEmitted() throws IOException {
        when(policyClient.validateInput(any(), eq(true))).thenReturn(successfulValidation());
        doThrow(new IllegalStateException("notification service unavailable")).when(notificationClient).notifyEvent(any());

        assertThatThrownBy(() -> handler("2").handleEvent(publicationRequestedEvent()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("notification service unavailable");

        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(1)).notifyEvent(eventCaptor.capture());
        assertThat(objectMapper.valueToTree(eventCaptor.getValue()).path("type").asText())
                .isEqualTo("DATA_PRODUCT_VERSION_PUBLICATION_APPROVED");
    }

    /*
    Scenario: parser version "1.0.0" selects the old 1.x parser and its output has no null fields (as /validate/report)
      Given the handler is configured with descriptor parser version "1.0.0"
      When the publication requested event is handled
      Then the afterState is the old parser output (e.g. info.entityType and info.id are populated)
      And it contains no null values
      And the data product id is computed with the configured identifier strategy
    */
    @Test
    void whenParserVersionIsOneDotZeroDotZeroThenOldParserOutputWithoutNullsIsSent() throws IOException {
        when(policyClient.validateInput(any(), eq(true))).thenReturn(successfulValidation());

        handler("1.0.0").handleEvent(publicationRequestedEvent());

        ArgumentCaptor<PolicyResPolicyEvaluationRequest> requestCaptor = ArgumentCaptor.forClass(PolicyResPolicyEvaluationRequest.class);
        verify(policyClient).validateInput(requestCaptor.capture(), eq(true));
        PolicyResPolicyEvaluationRequest request = requestCaptor.getValue();
        assertThat(request.getDataProductId()).isEqualTo(identifierStrategy.getId(DATA_PRODUCT_FQN));
        JsonNode info = request.getAfterState().path("dataProductVersion").path("info");
        assertThat(info.path("entityType").asText()).isEqualTo("dataproduct");
        assertThat(info.path("id").asText()).isEqualTo(identifierStrategy.getId(DATA_PRODUCT_FQN));
        assertThat(info.path("version").asText()).isEqualTo("1.0.0");
        assertThat(containsNullValue(request.getAfterState())).isFalse();
    }

    /*
    Scenario: parser version "2" sends the descriptor as stored
    */
    @Test
    void whenParserVersionIsTwoThenRawDescriptorIsSent() throws IOException {
        when(policyClient.validateInput(any(), eq(true))).thenReturn(successfulValidation());

        handler("2").handleEvent(publicationRequestedEvent());

        ArgumentCaptor<PolicyResPolicyEvaluationRequest> requestCaptor = ArgumentCaptor.forClass(PolicyResPolicyEvaluationRequest.class);
        verify(policyClient).validateInput(requestCaptor.capture(), eq(true));
        assertThat(requestCaptor.getValue().getAfterState().get("dataProductVersion")).isEqualTo(loadDescriptor("dpds-v1.0.0.json"));
    }

    private boolean containsNullValue(JsonNode node) {
        if (node.isNull()) {
            return true;
        }
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                if (containsNullValue(fields.next().getValue())) {
                    return true;
                }
            }
        }
        if (node.isArray()) {
            for (JsonNode element : node) {
                if (containsNullValue(element)) {
                    return true;
                }
            }
        }
        return false;
    }

    private PolicyResValidationResponse successfulValidation() {
        PolicyResValidationResponse validationResponse = new PolicyResValidationResponse();
        validationResponse.setResult(true);
        validationResponse.setPolicyResults(Collections.emptyList());
        return validationResponse;
    }

    private JsonNode loadDescriptor(String resourcePath) throws IOException {
        try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream("test-data/" + resourcePath)) {
            return objectMapper.readTree(inputStream);
        }
    }

    private NotificationDispatchRes.NotificationDispatchEventRes publicationRequestedEvent() throws IOException {
        ObjectNode dataProductNode = objectMapper.createObjectNode();
        dataProductNode.put("uuid", "dp-uuid");
        dataProductNode.put("fqn", DATA_PRODUCT_FQN);

        ObjectNode dataProductVersionNode = objectMapper.createObjectNode();
        dataProductVersionNode.put("uuid", "dpv-uuid");
        dataProductVersionNode.put("tag", "v1.0.0");
        dataProductVersionNode.put("versionNumber", "1.0.0");
        dataProductVersionNode.set("content", loadDescriptor("dpds-v1.0.0.json"));
        dataProductVersionNode.set("dataProduct", dataProductNode);

        ObjectNode content = objectMapper.createObjectNode();
        content.set("dataProductVersion", dataProductVersionNode);

        NotificationDispatchRes.NotificationDispatchEventRes event = new NotificationDispatchRes.NotificationDispatchEventRes();
        event.setSequenceId(1L);
        event.setResourceType("DATA_PRODUCT_VERSION");
        event.setResourceIdentifier("dpv-uuid");
        event.setType("DATA_PRODUCT_VERSION_PUBLICATION_REQUESTED");
        event.setEventTypeVersion("1.0.0");
        event.setEventContent(content);
        return event;
    }
}
