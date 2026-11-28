package org.opendatamesh.platform.pp.registry.rest.v2.controllers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.opendatamesh.platform.pp.registry.client.notification.NotificationClient;
import org.opendatamesh.platform.pp.registry.rest.v2.RegistryApplicationIT;
import org.opendatamesh.platform.pp.registry.rest.v2.RoutesV2;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductAdditionalRepoRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoOwnerTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoProviderTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductValidationStateRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.DataProductVersionAdditionalTagRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.DataProductVersionRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.DataProductVersionValidationStateRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.events.emitted.EmittedEventDataProductVersionDeletedRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.events.emitted.EmittedEventDataProductVersionPublicationRequestedRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.events.emitted.EmittedEventDataProductVersionPublishedRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.approve.DataProductVersionApproveCommandRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.approve.DataProductVersionApproveResultRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.delete.DataProductVersionDeleteCommandRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.documentationfieldsupdate.DataProductVersionDocumentationFieldsRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.documentationfieldsupdate.DataProductVersionDocumentationFieldsUpdateCommandRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.documentationfieldsupdate.DataProductVersionDocumentationFieldsUpdateResultRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.publish.DataProductVersionPublishCommandRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.publish.DataProductVersionPublishResultRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.reject.DataProductVersionRejectCommandRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproductversion.usecases.reject.DataProductVersionRejectResultRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.EventTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.EventTypeVersion;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.event.ResourceType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.ResourceUtils;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.*;

public class DataProductVersionUseCaseControllerIT extends RegistryApplicationIT {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final ObjectMapper staticObjectMapper = new ObjectMapper();
    private static JsonNode minimalDescriptorContent;

    @Autowired
    private NotificationClient notificationClient;

    @BeforeAll
    public static void setUpClass() throws IOException {
        minimalDescriptorContent = loadJsonResourceStatic("test-data/dpds-minimal-v1.0.0.json");
    }

    @BeforeEach
    public void setUp() {
        reset(notificationClient);
    }

    @AfterEach
    public void tearDown() {
        reset(notificationClient);
    }

    // ========== PUBLISH ENDPOINT TESTS ==========

    @Test
    public void whenPublishDataProductVersionWithValidDataThenReturnCreatedDataProductVersion() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-product");
        dataProduct.setDisplayName("test-publish-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create data product version
        DataProductVersionRes expectedDataProductVersion = new DataProductVersionRes();
        expectedDataProductVersion.setDataProduct(createdDataProduct);
        expectedDataProductVersion.setName("Test Version");
        expectedDataProductVersion.setDescription("Test Version Description");
        expectedDataProductVersion.setTag("v1.0.0");
        expectedDataProductVersion.setSpec("dpds");
        expectedDataProductVersion.setSpecVersion("1.0.0");
        expectedDataProductVersion.setCreatedBy("createdUser");
        expectedDataProductVersion.setUpdatedBy("updatedUser");

        // Create a simple JSON content with FQN matching the data product
        expectedDataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(expectedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        
        // Verify the response contains the expected values
        DataProductVersionRes actualDataProductVersion = response.getBody().getDataProductVersion();
        assertThat(actualDataProductVersion.getUuid()).isNotNull();
        assertThat(actualDataProductVersion.getName()).isEqualTo(expectedDataProductVersion.getName());
        assertThat(actualDataProductVersion.getDescription()).isEqualTo(expectedDataProductVersion.getDescription());
        assertThat(actualDataProductVersion.getTag()).isEqualTo(expectedDataProductVersion.getTag());
        assertThat(actualDataProductVersion.getSpec()).isEqualTo(expectedDataProductVersion.getSpec());
        assertThat(actualDataProductVersion.getSpecVersion()).isEqualTo(expectedDataProductVersion.getSpecVersion());
        assertThat(actualDataProductVersion.getValidationState()).isEqualTo(DataProductVersionValidationStateRes.PENDING);

        // Verify notification was sent
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient).notifyEvent(eventCaptor.capture());
        Object capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent).isInstanceOf(EmittedEventDataProductVersionPublicationRequestedRes.class);
        EmittedEventDataProductVersionPublicationRequestedRes event = (EmittedEventDataProductVersionPublicationRequestedRes) capturedEvent;
        assertThat(event.getResourceType()).isEqualTo(ResourceType.DATA_PRODUCT_VERSION);
        assertThat(event.getResourceIdentifier()).isEqualTo(actualDataProductVersion.getUuid());
        assertThat(event.getType()).isEqualTo(EventTypeRes.DATA_PRODUCT_VERSION_PUBLICATION_REQUESTED);
        assertThat(event.getEventTypeVersion()).isEqualTo(EventTypeVersion.V2_0_0.toString());
        assertThat(event.getEventContent()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersion()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersion().getUuid()).isEqualTo(actualDataProductVersion.getUuid());
        assertThat(event.getEventContent().getDataProductVersion().getTag()).isEqualTo(expectedDataProductVersion.getTag());
        // Verify previousDataProductVersion is null for first version
        assertThat(event.getEventContent().getPreviousDataProductVersion()).isNull();

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishSecondDataProductVersionThenPreviousVersionIsIncludedInEvent() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-second-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-second-product");
        dataProduct.setDisplayName("test-publish-second-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-second-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Publish first version
        DataProductVersionRes firstVersion = new DataProductVersionRes();
        firstVersion.setDataProduct(createdDataProduct);
        firstVersion.setName("Test Version 1");
        firstVersion.setDescription("Test Version 1 Description");
        firstVersion.setTag("v1.0.0");
        firstVersion.setSpec("dpds");
        firstVersion.setSpecVersion("1.0.0");
        
        firstVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        DataProductVersionPublishCommandRes firstPublishCommand = new DataProductVersionPublishCommandRes();
        firstPublishCommand.setDataProductVersion(firstVersion);

        ResponseEntity<DataProductVersionPublishResultRes> firstResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(firstPublishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(firstResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes firstPublishedVersion = firstResponse.getBody().getDataProductVersion();

        // Approve the first version: only an APPROVED version is a previous version
        approveVersion(firstPublishedVersion);
        
        // Reset mock to capture only the second event
        reset(notificationClient);
        
        // Publish second version
        DataProductVersionRes secondVersion = new DataProductVersionRes();
        secondVersion.setDataProduct(createdDataProduct);
        secondVersion.setName("Test Version 2");
        secondVersion.setDescription("Test Version 2 Description");
        secondVersion.setTag("v2.0.0");
        secondVersion.setSpec("dpds");
        secondVersion.setSpecVersion("1.0.0");
        
        JsonNode content2 = createMinimalDescriptorWithFqn(createdDataProduct.getFqn());
        ((ObjectNode) content2.get("info")).put("version", "2.0.0");
        secondVersion.setContent(content2);
        DataProductVersionPublishCommandRes secondPublishCommand = new DataProductVersionPublishCommandRes();
        secondPublishCommand.setDataProductVersion(secondVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> secondResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(secondPublishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(secondResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(secondResponse.getBody()).isNotNull();
        assertThat(secondResponse.getBody().getDataProductVersion()).isNotNull();
        
        DataProductVersionRes secondPublishedVersion = secondResponse.getBody().getDataProductVersion();
        
        // Verify notification was sent with previous version
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient).notifyEvent(eventCaptor.capture());
        Object capturedEvent = eventCaptor.getValue();
        assertThat(capturedEvent).isInstanceOf(EmittedEventDataProductVersionPublicationRequestedRes.class);
        EmittedEventDataProductVersionPublicationRequestedRes event = (EmittedEventDataProductVersionPublicationRequestedRes) capturedEvent;
        assertThat(event.getResourceType()).isEqualTo(ResourceType.DATA_PRODUCT_VERSION);
        assertThat(event.getResourceIdentifier()).isEqualTo(secondPublishedVersion.getUuid());
        assertThat(event.getType()).isEqualTo(EventTypeRes.DATA_PRODUCT_VERSION_PUBLICATION_REQUESTED);
        assertThat(event.getEventTypeVersion()).isEqualTo(EventTypeVersion.V2_0_0.toString());
        assertThat(event.getEventContent()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersion()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersion().getUuid()).isEqualTo(secondPublishedVersion.getUuid());
        assertThat(event.getEventContent().getDataProductVersion().getTag()).isEqualTo(secondVersion.getTag());
        // Verify previousDataProductVersion is set and matches the first version
        assertThat(event.getEventContent().getPreviousDataProductVersion()).isNotNull();
        assertThat(event.getEventContent().getPreviousDataProductVersion().getUuid()).isEqualTo(firstPublishedVersion.getUuid());
        assertThat(event.getEventContent().getPreviousDataProductVersion().getTag()).isEqualTo(firstPublishedVersion.getTag());

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishSecondDataProductVersionAndFirstIsNotApprovedThenNoPreviousVersionIsIncludedInEvent() {
        // Given - a data product with a PENDING first version
        DataProductRes createdDataProduct = createApprovedDataProduct("test-publish-domain", "test-publish-previous-not-approved");
        DataProductVersionRes firstVersion = newPublishVersion(createdDataProduct, "v1.0.0");
        ResponseEntity<DataProductVersionPublishResultRes> firstResponse = publish(firstVersion);
        assertThat(firstResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        reset(notificationClient);

        DataProductVersionRes secondVersion = newPublishVersion(createdDataProduct, "v2.0.0");
        secondVersion.setContent(createMinimalDescriptorWithFqnAndVersion(createdDataProduct.getFqn(), "2.0.0"));

        // When
        ResponseEntity<DataProductVersionPublishResultRes> secondResponse = publish(secondVersion);

        // Then
        assertThat(secondResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient).notifyEvent(eventCaptor.capture());
        EmittedEventDataProductVersionPublicationRequestedRes event = (EmittedEventDataProductVersionPublicationRequestedRes) eventCaptor.getValue();
        assertThat(event.getEventContent().getPreviousDataProductVersion()).isNull();

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenRepublishRejectedVersionWithItsOldUuidThenANewVersionIsCreated() {
        // Given - a published and then rejected version
        DataProductRes createdDataProduct = createApprovedDataProduct("test-publish-domain", "test-republish-rejected-product");
        ResponseEntity<DataProductVersionPublishResultRes> firstResponse = publish(newPublishVersion(createdDataProduct, "v1.0.0"));
        assertThat(firstResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes rejectedVersion = firstResponse.getBody().getDataProductVersion();

        DataProductVersionRejectCommandRes rejectCommand = new DataProductVersionRejectCommandRes();
        rejectCommand.setDataProductVersion(rejectedVersion);
        ResponseEntity<DataProductVersionRejectResultRes> rejectResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/reject"),
                new HttpEntity<>(rejectCommand),
                DataProductVersionRejectResultRes.class
        );
        assertThat(rejectResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

        // The client re-sends the same version, including the uuid of the rejected (and now deleted) row
        DataProductVersionRes republishedVersion = newPublishVersion(createdDataProduct, "v1.0.0");
        republishedVersion.setUuid(rejectedVersion.getUuid());

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = publish(republishedVersion);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes createdVersion = response.getBody().getDataProductVersion();
        assertThat(createdVersion.getUuid()).isNotNull().isNotEqualTo(rejectedVersion.getUuid());
        assertThat(createdVersion.getValidationState()).isEqualTo(DataProductVersionValidationStateRes.PENDING);

        ResponseEntity<DataProductVersionRes> oldVersionResponse = rest.getForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/" + rejectedVersion.getUuid()),
                DataProductVersionRes.class
        );
        assertThat(oldVersionResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishVersionWithTheUuidOfAnExistingVersionThenTheExistingVersionIsNotOverwritten() {
        // Given - an existing version
        DataProductRes createdDataProduct = createApprovedDataProduct("test-publish-domain", "test-publish-existing-uuid-product");
        ResponseEntity<DataProductVersionPublishResultRes> firstResponse = publish(newPublishVersion(createdDataProduct, "v1.0.0"));
        assertThat(firstResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes existingVersion = firstResponse.getBody().getDataProductVersion();

        DataProductVersionRes secondVersion = newPublishVersion(createdDataProduct, "v2.0.0");
        secondVersion.setContent(createMinimalDescriptorWithFqnAndVersion(createdDataProduct.getFqn(), "2.0.0"));
        secondVersion.setUuid(existingVersion.getUuid());

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = publish(secondVersion);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().getDataProductVersion().getUuid()).isNotEqualTo(existingVersion.getUuid());
        ResponseEntity<DataProductVersionRes> existingVersionResponse = rest.getForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/" + existingVersion.getUuid()),
                DataProductVersionRes.class
        );
        assertThat(existingVersionResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(existingVersionResponse.getBody().getTag()).isEqualTo("v1.0.0");
        assertThat(existingVersionResponse.getBody().getVersionNumber()).isEqualTo("1.0.0");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenUpdateDocumentationFieldsWithNullDataProductVersionThenReturnBadRequest() {
        // Given
        DataProductVersionDocumentationFieldsUpdateCommandRes command = new DataProductVersionDocumentationFieldsUpdateCommandRes();

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/update-documentation-fields"),
                new HttpEntity<>(command),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenPublishDataProductVersionWithNullDataProductVersionThenReturnBadRequest() throws IOException {
        // Given
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(null);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenPublishDataProductVersionWithNullDataProductThenReturnBadRequest() throws IOException {
        // Given
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(null);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        
        dataProductVersion.setContent(minimalDescriptorContent);
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenPublishDataProductVersionWithNullNameThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-product-null-name");
        dataProduct.setDomain("test-publish-domain-null-name");
        dataProduct.setFqn("test-publish-domain-null-name:test-publish-product-null-name");
        dataProduct.setDisplayName("test-publish-product-null-name Display Name");
        dataProduct.setDescription("Test Description for test-publish-product-null-name");

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName(null);
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        
        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithNullContentThenReturnBadRequest() {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-product-null-content");
        dataProduct.setDomain("test-publish-domain-null-content");
        dataProduct.setFqn("test-publish-domain-null-content:test-publish-product-null-content");
        dataProduct.setDisplayName("test-publish-product-null-content Display Name");
        dataProduct.setDescription("Test Description for test-publish-product-null-content");

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setContent(null);
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithExistingPendingVersionThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-product");
        dataProduct.setDisplayName("test-publish-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);
        
        // Create the data product first
        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Publish first version
        DataProductVersionRes firstVersion = new DataProductVersionRes();
        firstVersion.setDataProduct(createdDataProduct);
        firstVersion.setName("Test Version 1");
        firstVersion.setDescription("Test Version 1 Description");
        firstVersion.setTag("v1.0.0");
        firstVersion.setSpec("dpds");
        firstVersion.setSpecVersion("1.0.0");
        
        // Create a simple JSON content with FQN matching the data product
        firstVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        DataProductVersionPublishCommandRes firstPublishCommand = new DataProductVersionPublishCommandRes();
        firstPublishCommand.setDataProductVersion(firstVersion);

        ResponseEntity<DataProductVersionPublishResultRes> firstResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(firstPublishCommand),
                DataProductVersionPublishResultRes.class
        );

        assertThat(firstResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // Try to publish another version with the same version number
        DataProductVersionRes secondVersion = new DataProductVersionRes();
        secondVersion.setDataProduct(createdDataProduct);
        secondVersion.setName("Test Version 2");
        secondVersion.setDescription("Test Version 2 Description");
        secondVersion.setTag("v1.0.0");
        secondVersion.setSpec("dpds");
        secondVersion.setSpecVersion("1.0.0");
        
        // Create a simple JSON content with FQN matching the data product
        secondVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        DataProductVersionPublishCommandRes secondPublishCommand = new DataProductVersionPublishCommandRes();
        secondPublishCommand.setDataProductVersion(secondVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(secondPublishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithNonApprovedDataProductThenReturnBadRequest() throws IOException {
        // Given - First create a data product (it will be in PENDING state by default)
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-non-approved-product");
        dataProduct.setDomain("test-publish-non-approved-domain");
        dataProduct.setFqn("test-publish-non-approved-domain:test-publish-non-approved-product");
        dataProduct.setDisplayName("test-publish-non-approved-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-non-approved-product");
        dataProduct.setValidationState(DataProductValidationStateRes.PENDING);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Verify the data product is in PENDING state (not approved)
        assertThat(createdDataProduct.getValidationState()).isEqualTo(DataProductValidationStateRes.PENDING);
        
        // Create data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        // Create a simple JSON content with FQN matching the data product
        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When - Try to publish the data product version
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then - Should return Bad Request because the data product is not approved
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("must be APPROVED in order to publish a Data Product Version");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionThenVersionNumberIsExtractedFromDescriptorAndSet() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-version-extraction-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-version-extraction-product");
        dataProduct.setDisplayName("test-publish-version-extraction-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-version-extraction-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create data product version with descriptor containing version "1.0.0" in info section
        DataProductVersionRes expectedDataProductVersion = new DataProductVersionRes();
        expectedDataProductVersion.setDataProduct(createdDataProduct);
        expectedDataProductVersion.setName("Test Version");
        expectedDataProductVersion.setDescription("Test Version Description");
        expectedDataProductVersion.setTag("v1.0.0");
        expectedDataProductVersion.setSpec("dpds");
        expectedDataProductVersion.setSpecVersion("1.0.0");
        expectedDataProductVersion.setCreatedBy("createdUser");
        expectedDataProductVersion.setUpdatedBy("updatedUser");

        // Create a JSON content with version "1.0.0" in info section and FQN matching the data product
        expectedDataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(expectedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        
        // Verify the version number was correctly extracted from the descriptor and set
        DataProductVersionRes actualDataProductVersion = response.getBody().getDataProductVersion();
        assertThat(actualDataProductVersion.getVersionNumber()).isNotNull();
        assertThat(actualDataProductVersion.getVersionNumber()).isEqualTo("1.0.0");
        
        // Verify other expected values are still set correctly
        assertThat(actualDataProductVersion.getUuid()).isNotNull();
        assertThat(actualDataProductVersion.getName()).isEqualTo(expectedDataProductVersion.getName());
        assertThat(actualDataProductVersion.getTag()).isEqualTo(expectedDataProductVersion.getTag());

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithMissingInfoComponentThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-missing-info-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-missing-info-product");
        dataProduct.setDisplayName("test-publish-missing-info-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-missing-info-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create data product version with invalid descriptor (missing info component)
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        // Descriptor without info component
        String invalidDescriptorContent = """
            {
              "dataProductDescriptor" : "1.0.0",
              "interfaceComponents" : {
                "outputPorts" : [ ]
              }
            }
        """;
        
        JsonNode content = objectMapper.readTree(invalidDescriptorContent);
        dataProductVersion.setContent(content);
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("info");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithMissingInfoFullyQualifiedNameThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-missing-fqn-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-missing-fqn-product");
        dataProduct.setDisplayName("test-publish-missing-fqn-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-missing-fqn-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create data product version with invalid descriptor (missing fullyQualifiedName in info)
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        // Descriptor without fullyQualifiedName in info
        String invalidDescriptorContent = """
            {
              "dataProductDescriptor" : "1.0.0",
              "info" : {
                "domain" : "testDomain",
                "name" : "testDataProduct",
                "displayName" : "testDataProduct",
                "description" : "",
                "version" : "1.0.0",
                "owner" : {
                  "id" : "owner@example.com"
                }
              },
              "interfaceComponents" : {
                "outputPorts" : [ ]
              }
            }
        """;
        
        JsonNode content = objectMapper.readTree(invalidDescriptorContent);
        dataProductVersion.setContent(content);
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("fullyQualifiedName");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithDescriptorFqnNotMatchingDataProductThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-fqn-mismatch-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-fqn-mismatch-product");
        dataProduct.setDisplayName("test-publish-fqn-mismatch-product Display Name");
        dataProduct.setDescription("Test Description");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        // Create data product version with descriptor whose FQN does not match the data product
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");

        JsonNode content = createMinimalDescriptorWithFqn("wrong-fqn:does-not-match");
        dataProductVersion.setContent(content);

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("fullyQualifiedName");
        assertThat(response.getBody()).contains("does not match");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithMissingInfoNameThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-missing-name-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-missing-name-product");
        dataProduct.setDisplayName("test-publish-missing-name-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-missing-name-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create data product version with invalid descriptor (missing name in info)
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        // Descriptor without name in info (FQN must match data product to reach name validation)
        JsonNode content = createMinimalDescriptorWithFqn(createdDataProduct.getFqn());
        ((ObjectNode) content.get("info")).remove("name");
        dataProductVersion.setContent(content);
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("info.name");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenPublishDataProductVersionWithInvalidPortEntityTypeThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-invalid-entitytype-product");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-invalid-entitytype-product");
        dataProduct.setDisplayName("test-publish-invalid-entitytype-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-invalid-entitytype-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create data product version with invalid descriptor (invalid entityType in input port)
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        // Descriptor with invalid entityType in input port (FQN must match data product to reach entityType validation)
        JsonNode content = createMinimalDescriptorWithFqn(createdDataProduct.getFqn());
        ((ObjectNode) content.get("interfaceComponents")).putArray("inputPorts")
                .addObject()
                .put("name", "testInputPort")
                .put("version", "1.0.0")
                .put("entityType", "wrongtype");
        dataProductVersion.setContent(content);
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("entityType");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    // ========== UPDATE DOCUMENTATION FIELDS ENDPOINT TESTS ==========

    @Test
    public void whenUpdateDataProductVersionWithValidDataThenReturnUpdatedDataProductVersion() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-update-product");
        dataProduct.setDomain("test-publish-update-domain");
        dataProduct.setFqn("test-publish-update-domain:test-publish-product");
        dataProduct.setDisplayName("test-publish-update-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-update-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        // Create data product version to be modified
        DataProductVersionRes expectedDataProductVersion = new DataProductVersionRes();
        expectedDataProductVersion.setDataProduct(createdDataProduct);
        expectedDataProductVersion.setName("Test Version");
        expectedDataProductVersion.setDescription("Test Version Description");
        expectedDataProductVersion.setTag("v1.0.0");
        expectedDataProductVersion.setSpec("dpds");
        expectedDataProductVersion.setSpecVersion("1.0.0");
        expectedDataProductVersion.setCreatedBy("createdUser");
        expectedDataProductVersion.setUpdatedBy("updatedUser");

        // Create a simple JSON content with FQN matching the data product
        expectedDataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(expectedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        DataProductVersionRes publishedVersion = response.getBody().getDataProductVersion();

        // Create data product version to update the previous
        DataProductVersionDocumentationFieldsRes updatedDataProductVersion = new DataProductVersionDocumentationFieldsRes();
        updatedDataProductVersion.setUuid(publishedVersion.getUuid()); // Set UUID from published version
        updatedDataProductVersion.setName("Test Version updated");
        updatedDataProductVersion.setDescription("Test Version Description Updated");
        updatedDataProductVersion.setUpdatedBy("updatedUserUpdated");

        DataProductVersionDocumentationFieldsUpdateCommandRes updateCommand = new DataProductVersionDocumentationFieldsUpdateCommandRes();
        updateCommand.setDataProductVersion(updatedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionDocumentationFieldsUpdateResultRes> responseUpdate = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/update-documentation-fields"),
                new HttpEntity<>(updateCommand),
                DataProductVersionDocumentationFieldsUpdateResultRes.class
        );

        // Then
        assertThat(responseUpdate.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(responseUpdate.getBody()).isNotNull();
        assertThat(responseUpdate.getBody().getDataProductVersion()).isNotNull();

        // Verify the response contains the expected values
        DataProductVersionRes actualDataProductVersion = responseUpdate.getBody().getDataProductVersion();
        assertThat(actualDataProductVersion.getUuid()).isNotNull();
        assertThat(actualDataProductVersion.getName()).isEqualTo(updatedDataProductVersion.getName());
        assertThat(actualDataProductVersion.getDescription()).isEqualTo(updatedDataProductVersion.getDescription());

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());

    }

    @Test
    public void whenUpdateDataProductVersionWithNullNameThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-update-nullname-product");
        dataProduct.setDomain("test-publish-update-nullname-domain");
        dataProduct.setFqn("test-publish-update-nullname-domain:test-publish-product");
        dataProduct.setDisplayName("test-publish-update-nullname-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-update-nullname-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        // Create data product version to be modified
        DataProductVersionRes expectedDataProductVersion = new DataProductVersionRes();
        expectedDataProductVersion.setDataProduct(createdDataProduct);
        expectedDataProductVersion.setName("Test Version");
        expectedDataProductVersion.setDescription("Test Version Description");
        expectedDataProductVersion.setTag("v1.0.0");
        expectedDataProductVersion.setSpec("dpds");
        expectedDataProductVersion.setSpecVersion("1.0.0");
        expectedDataProductVersion.setCreatedBy("createdUser");
        expectedDataProductVersion.setUpdatedBy("updatedUser");

        // Create a simple JSON content with FQN matching the data product
        expectedDataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(expectedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        DataProductVersionRes publishedVersion = response.getBody().getDataProductVersion();

        // Create data product version to update the previous
        DataProductVersionDocumentationFieldsRes updatedDataProductVersion = new DataProductVersionDocumentationFieldsRes();
        updatedDataProductVersion.setUuid(publishedVersion.getUuid()); // Set UUID from published version
        updatedDataProductVersion.setName(null);
        updatedDataProductVersion.setDescription("Test Version Description Updated");
        updatedDataProductVersion.setUpdatedBy("updatedUserUpdated");

        DataProductVersionDocumentationFieldsUpdateCommandRes updateCommand = new DataProductVersionDocumentationFieldsUpdateCommandRes();
        updateCommand.setDataProductVersion(updatedDataProductVersion);

        // When
        ResponseEntity<String> responseUpdate = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/update-documentation-fields"),
                new HttpEntity<>(updateCommand),
                String.class
        );

        // Then
        assertThat(responseUpdate.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(responseUpdate.getBody()).contains("Version name is required for data product version documentation fields update");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenUpdateDataProductVersionWithNoExistingUuidThenReturnNotFound() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-update-erroruuid-product");
        dataProduct.setDomain("test-publish-update-erroruuid-domain");
        dataProduct.setFqn("test-publish-update-erroruuid-domain:test-publish-product");
        dataProduct.setDisplayName("test-publish-update-erroruuid-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-update-erroruuid-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        // Create data product version to be modified
        DataProductVersionRes expectedDataProductVersion = new DataProductVersionRes();
        expectedDataProductVersion.setDataProduct(createdDataProduct);
        expectedDataProductVersion.setName("Test Version");
        expectedDataProductVersion.setDescription("Test Version Description");
        expectedDataProductVersion.setTag("v1.0.0");
        expectedDataProductVersion.setSpec("dpds");
        expectedDataProductVersion.setSpecVersion("1.0.0");
        expectedDataProductVersion.setCreatedBy("createdUser");
        expectedDataProductVersion.setUpdatedBy("updatedUser");

        // Create a simple JSON content with FQN matching the data product
        expectedDataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(expectedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        DataProductVersionRes publishedVersion = response.getBody().getDataProductVersion();

        // Create data product version to update the previous
        DataProductVersionDocumentationFieldsRes updatedDataProductVersion = new DataProductVersionDocumentationFieldsRes();
        updatedDataProductVersion.setUuid("uuid-error");
        updatedDataProductVersion.setName("Test Version Name updated");
        updatedDataProductVersion.setDescription("Test Version Description Updated");
        updatedDataProductVersion.setUpdatedBy("updatedUserUpdated");

        DataProductVersionDocumentationFieldsUpdateCommandRes updateCommand = new DataProductVersionDocumentationFieldsUpdateCommandRes();
        updateCommand.setDataProductVersion(updatedDataProductVersion);

        // When
        ResponseEntity<String> responseUpdate = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/update-documentation-fields"),
                new HttpEntity<>(updateCommand),
                String.class
        );

        // Then
        assertThat(responseUpdate.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenUpdateDataProductVersionWithNullUuidThenReturnBadRequest() throws IOException {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-update-nulluuid-product");
        dataProduct.setDomain("test-publish-update-nulluuid-domain");
        dataProduct.setFqn("test-publish-update-nulluuid-domain:test-publish-product");
        dataProduct.setDisplayName("test-publish-update-nulluuid-product Display Name");
        dataProduct.setDescription("Test Description for test-publish-update-nulluuid-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        // Create data product version to be modified
        DataProductVersionRes expectedDataProductVersion = new DataProductVersionRes();
        expectedDataProductVersion.setDataProduct(createdDataProduct);
        expectedDataProductVersion.setName("Test Version");
        expectedDataProductVersion.setDescription("Test Version Description");
        expectedDataProductVersion.setTag("v1.0.0");
        expectedDataProductVersion.setSpec("dpds");
        expectedDataProductVersion.setSpecVersion("1.0.0");
        expectedDataProductVersion.setCreatedBy("createdUser");
        expectedDataProductVersion.setUpdatedBy("updatedUser");

        // Create a simple JSON content with FQN matching the data product
        expectedDataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(expectedDataProductVersion);

        // When
        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        DataProductVersionRes publishedVersion = response.getBody().getDataProductVersion();

        // Create data product version to update the previous
        DataProductVersionDocumentationFieldsRes updatedDataProductVersion = new DataProductVersionDocumentationFieldsRes();
        updatedDataProductVersion.setUuid(null);
        updatedDataProductVersion.setName("Test Version Name updated");
        updatedDataProductVersion.setDescription("Test Version Description Updated");
        updatedDataProductVersion.setUpdatedBy("updatedUserUpdated");

        DataProductVersionDocumentationFieldsUpdateCommandRes updateCommand = new DataProductVersionDocumentationFieldsUpdateCommandRes();
        updateCommand.setDataProductVersion(updatedDataProductVersion);

        // When
        ResponseEntity<String> responseUpdate = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/update-documentation-fields"),
                new HttpEntity<>(updateCommand),
                String.class
        );

        // Then
        assertThat(responseUpdate.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(responseUpdate.getBody()).contains("UUID is required for data product version documentation fields update");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    // ========== APPROVE ENDPOINT TESTS ==========

    @Test
    public void whenApproveDataProductVersionWithValidDataThenReturnApprovedDataProductVersion() throws IOException {
        // Given - First create and publish a data product version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-approve-product");
        dataProduct.setDomain("test-approve-domain");
        dataProduct.setFqn("test-approve-domain:test-approve-product");
        dataProduct.setDisplayName("test-approve-product Display Name");
        dataProduct.setDescription("Test Description for test-approve-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);
        
        // Create the data product first
        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        
        DataProductVersionApproveCommandRes approveCommand = new DataProductVersionApproveCommandRes();
        approveCommand.setDataProductVersion(publishedVersion);

        // When
        ResponseEntity<DataProductVersionApproveResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/approve"),
                new HttpEntity<>(approveCommand),
                DataProductVersionApproveResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        
        // Verify the response contains the expected values
        DataProductVersionRes actualDataProductVersion = response.getBody().getDataProductVersion();
        assertThat(actualDataProductVersion.getUuid()).isEqualTo(publishedVersion.getUuid());
        assertThat(actualDataProductVersion.getValidationState()).isEqualTo(DataProductVersionValidationStateRes.APPROVED);

        // Verify notifications were sent (publish and approve)
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(2)).notifyEvent(eventCaptor.capture());
        java.util.List<Object> capturedEvents = eventCaptor.getAllValues();
        // Verify the last event (approve notification)
        Object capturedEvent = capturedEvents.get(capturedEvents.size() - 1);
        assertThat(capturedEvent).isInstanceOf(EmittedEventDataProductVersionPublishedRes.class);
        EmittedEventDataProductVersionPublishedRes event = (EmittedEventDataProductVersionPublishedRes) capturedEvent;
        assertThat(event.getResourceType()).isEqualTo(ResourceType.DATA_PRODUCT_VERSION);
        assertThat(event.getResourceIdentifier()).isEqualTo(publishedVersion.getUuid());
        assertThat(event.getType()).isEqualTo(EventTypeRes.DATA_PRODUCT_VERSION_PUBLISHED);
        assertThat(event.getEventTypeVersion()).isEqualTo(EventTypeVersion.V2_0_0.toString());
        assertThat(event.getEventContent()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersion()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersion().getUuid()).isEqualTo(publishedVersion.getUuid());
        assertThat(event.getEventContent().getDataProductVersion().getValidationState()).isEqualTo(DataProductVersionValidationStateRes.APPROVED);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenApproveDataProductVersionWithNullDataProductVersionThenReturnBadRequest() {
        // Given
        DataProductVersionApproveCommandRes approveCommand = new DataProductVersionApproveCommandRes();
        approveCommand.setDataProductVersion(null);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/approve"),
                new HttpEntity<>(approveCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenApproveDataProductVersionWithNullUuidThenReturnBadRequest() {
        // Given
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setUuid(null);
        
        DataProductVersionApproveCommandRes approveCommand = new DataProductVersionApproveCommandRes();
        approveCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/approve"),
                new HttpEntity<>(approveCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenApproveAlreadyApprovedDataProductVersionThenReturnBadRequest() throws IOException {
        // Given - First create, publish and approve a data product version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-approve-product-2");
        dataProduct.setDomain("test-approve-domain-2");
        dataProduct.setFqn("test-approve-domain-2:test-approve-product-2");
        dataProduct.setDisplayName("test-approve-product Display Name");
        dataProduct.setDescription("Test Description for test-approve-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);
        
        // Create the data product first
        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        
        // Approve the published version
        DataProductVersionApproveCommandRes approveCommand = new DataProductVersionApproveCommandRes();
        approveCommand.setDataProductVersion(publishedVersion);

        ResponseEntity<DataProductVersionApproveResultRes> approveResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/approve"),
                new HttpEntity<>(approveCommand),
                DataProductVersionApproveResultRes.class
        );
        assertThat(approveResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        DataProductVersionRes approvedVersion = approveResponse.getBody().getDataProductVersion();
        
        DataProductVersionApproveCommandRes approveCommand2 = new DataProductVersionApproveCommandRes();
        approveCommand2.setDataProductVersion(approvedVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/approve"),
                new HttpEntity<>(approveCommand2),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    // ========== REJECT ENDPOINT TESTS ==========

    @Test
    public void whenRejectDataProductVersionWithValidDataThenReturnRejectedDataProductVersion() throws IOException {
        // Given - First create and publish a data product version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-reject-product");
        dataProduct.setDomain("test-reject-domain");
        dataProduct.setFqn("test-reject-domain:test-reject-product");
        dataProduct.setDisplayName("test-reject-product Display Name");
        dataProduct.setDescription("Test Description for test-reject-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);
        
        // Create the data product first
        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        
        DataProductVersionRejectCommandRes rejectCommand = new DataProductVersionRejectCommandRes();
        rejectCommand.setDataProductVersion(publishedVersion);

        // When
        ResponseEntity<DataProductVersionRejectResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/reject"),
                new HttpEntity<>(rejectCommand),
                DataProductVersionRejectResultRes.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDataProductVersion()).isNotNull();
        
        // Verify the response contains the expected values
        DataProductVersionRes actualDataProductVersion = response.getBody().getDataProductVersion();
        assertThat(actualDataProductVersion.getUuid()).isEqualTo(publishedVersion.getUuid());
        assertThat(actualDataProductVersion.getValidationState()).isEqualTo(DataProductVersionValidationStateRes.REJECTED);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenRejectDataProductVersionWithNullDataProductVersionThenReturnBadRequest() {
        // Given
        DataProductVersionRejectCommandRes rejectCommand = new DataProductVersionRejectCommandRes();
        rejectCommand.setDataProductVersion(null);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/reject"),
                new HttpEntity<>(rejectCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenRejectDataProductVersionWithNullUuidThenReturnBadRequest() {
        // Given
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setUuid(null);
        
        DataProductVersionRejectCommandRes rejectCommand = new DataProductVersionRejectCommandRes();
        rejectCommand.setDataProductVersion(dataProductVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/reject"),
                new HttpEntity<>(rejectCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenRejectAlreadyRejectedDataProductVersionThenReturnBadRequest() throws IOException {
        // Given - First create, publish and reject a data product version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-reject-product-2");
        dataProduct.setDomain("test-reject-domain-2");
        dataProduct.setFqn("test-reject-domain-2:test-reject-product-2");
        dataProduct.setDisplayName("test-reject-product Display Name");
        dataProduct.setDescription("Test Description for test-reject-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);
        
        // Create the data product first
        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        
        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");
        
        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));
        
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        
        // Reject the published version
        DataProductVersionRejectCommandRes rejectCommand = new DataProductVersionRejectCommandRes();
        rejectCommand.setDataProductVersion(publishedVersion);

        ResponseEntity<DataProductVersionRejectResultRes> rejectResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/reject"),
                new HttpEntity<>(rejectCommand),
                DataProductVersionRejectResultRes.class
        );
        assertThat(rejectResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        DataProductVersionRes rejectedVersion = rejectResponse.getBody().getDataProductVersion();
        
        DataProductVersionRejectCommandRes rejectCommand2 = new DataProductVersionRejectCommandRes();
        rejectCommand2.setDataProductVersion(rejectedVersion);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/reject"),
                new HttpEntity<>(rejectCommand2),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("can be rejected only if in PENDING state");

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    // ========== DELETE ENDPOINT TESTS ==========

    @Test
    public void whenDeleteDataProductVersionWithValidUuidThenReturnNoContent() throws IOException {
        // Given - First create a data product and publish a version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-delete-product");
        dataProduct.setDomain("test-delete-domain");
        dataProduct.setFqn("test-delete-domain:test-delete-product");
        dataProduct.setDisplayName("test-delete-product Display Name");
        dataProduct.setDescription("Test Description for test-delete-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setVersionNumber("1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");

        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        String createdVersionUuid = publishedVersion.getUuid();
        String createdFqn = createdDataProduct.getFqn();
        String createdTag = publishedVersion.getTag();
        String createdVersionNumber = publishedVersion.getVersionNumber();

        // Given - Create delete command with UUID
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductVersionUuid(createdVersionUuid);

        // When
        ResponseEntity<Void> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                Void.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Verify that the data product version was actually deleted
        ResponseEntity<String> getResponse = rest.getForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/" + createdVersionUuid),
                String.class
        );
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Verify notifications were sent (publish and delete)
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(notificationClient, times(2)).notifyEvent(eventCaptor.capture());
        java.util.List<Object> capturedEvents = eventCaptor.getAllValues();
        // Verify the last event (delete notification)
        Object capturedEvent = capturedEvents.get(capturedEvents.size() - 1);
        assertThat(capturedEvent).isInstanceOf(EmittedEventDataProductVersionDeletedRes.class);
        EmittedEventDataProductVersionDeletedRes event = (EmittedEventDataProductVersionDeletedRes) capturedEvent;
        assertThat(event.getResourceType()).isEqualTo(ResourceType.DATA_PRODUCT_VERSION);
        assertThat(event.getResourceIdentifier()).isEqualTo(createdVersionUuid);
        assertThat(event.getType()).isEqualTo(EventTypeRes.DATA_PRODUCT_VERSION_DELETED);
        assertThat(event.getEventTypeVersion()).isEqualTo(EventTypeVersion.V2_0_0.toString());
        assertThat(event.getEventContent()).isNotNull();
        assertThat(event.getEventContent().getDataProductVersionUuid()).isEqualTo(createdVersionUuid);
        assertThat(event.getEventContent().getDataProductFqn()).isEqualTo(createdFqn);
        assertThat(event.getEventContent().getDataProductVersionNumber()).isEqualTo(createdVersionNumber);
        assertThat(event.getEventContent().getDataProductVersionTag()).isEqualTo(createdTag);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenDeleteDataProductVersionWithValidFqnAndTagThenReturnNoContent() throws IOException {
        // Given - First create a data product and publish a version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-delete-fqn-product");
        dataProduct.setDomain("test-delete-domain");
        dataProduct.setFqn("test-delete-domain:test-delete-fqn-product");
        dataProduct.setDisplayName("test-delete-fqn-product Display Name");
        dataProduct.setDescription("Test Description for test-delete-fqn-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        String createdFqn = createdDataProduct.getFqn();

        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");

        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        String createdVersionUuid = publishedVersion.getUuid();
        String createdTag = publishedVersion.getTag();

        // Given - Create delete command with FQN and tag
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductFqn(createdFqn);
        deleteCommand.setDataProductVersionTag(createdTag);

        // When
        ResponseEntity<Void> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                Void.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Verify that the data product version was actually deleted
        ResponseEntity<String> getResponse = rest.getForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/" + createdVersionUuid),
                String.class
        );
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenDeleteDataProductVersionWithBothUuidAndFqnTagThenReturnNoContent() throws IOException {
        // Given - First create a data product and publish a version
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-delete-both-product");
        dataProduct.setDomain("test-delete-domain");
        dataProduct.setFqn("test-delete-domain:test-delete-both-product");
        dataProduct.setDisplayName("test-delete-both-product Display Name");
        dataProduct.setDescription("Test Description for test-delete-both-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        String createdFqn = createdDataProduct.getFqn();

        // Create and publish a data product version
        DataProductVersionRes dataProductVersion = new DataProductVersionRes();
        dataProductVersion.setDataProduct(createdDataProduct);
        dataProductVersion.setName("Test Version");
        dataProductVersion.setDescription("Test Version Description");
        dataProductVersion.setTag("v1.0.0");
        dataProductVersion.setSpec("dpds");
        dataProductVersion.setSpecVersion("1.0.0");

        dataProductVersion.setContent(createMinimalDescriptorWithFqn(createdDataProduct.getFqn()));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);

        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(publishResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes publishedVersion = publishResponse.getBody().getDataProductVersion();
        String createdVersionUuid = publishedVersion.getUuid();
        String createdTag = publishedVersion.getTag();

        // Given - Create delete command with both UUID and FQN+tag (UUID should be preferred)
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductVersionUuid(createdVersionUuid);
        deleteCommand.setDataProductFqn(createdFqn);
        deleteCommand.setDataProductVersionTag(createdTag);

        // When
        ResponseEntity<Void> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                Void.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        // Verify that the data product version was actually deleted
        ResponseEntity<String> getResponse = rest.getForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/" + createdVersionUuid),
                String.class
        );
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenDeleteDataProductVersionWithNonExistentUuidThenReturnNotFound() {
        // Given
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductVersionUuid("non-existent-uuid-123");

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    public void whenDeleteDataProductVersionWithNonExistentFqnThenReturnNotFound() {
        // Given
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductFqn("non.existent:non-existent-product");
        deleteCommand.setDataProductVersionTag("v1.0.0");

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    public void whenDeleteDataProductVersionWithNonExistentTagThenReturnNotFound() {
        // Given - First create a data product
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-delete-nonexistent-tag-product");
        dataProduct.setDomain("test-delete-domain");
        dataProduct.setFqn("test-delete-domain:test-delete-nonexistent-tag-product");
        dataProduct.setDisplayName("test-delete-nonexistent-tag-product Display Name");
        dataProduct.setDescription("Test Description for test-delete-nonexistent-tag-product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(dataProductResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductRes createdDataProduct = dataProductResponse.getBody();
        String createdFqn = createdDataProduct.getFqn();

        // Given - Create delete command with non-existent tag
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductFqn(createdFqn);
        deleteCommand.setDataProductVersionTag("non-existent-tag");

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Cleanup
        cleanupDataProduct(createdDataProduct.getUuid());
    }

    @Test
    public void whenDeleteDataProductVersionWithNullUuidAndFqnTagThenReturnBadRequest() {
        // Given
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductVersionUuid(null);
        deleteCommand.setDataProductFqn(null);
        deleteCommand.setDataProductVersionTag(null);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenDeleteDataProductVersionWithEmptyUuidAndFqnTagThenReturnBadRequest() {
        // Given
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductVersionUuid("");
        deleteCommand.setDataProductFqn("");
        deleteCommand.setDataProductVersionTag("");

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenDeleteDataProductVersionWithOnlyFqnThenReturnBadRequest() {
        // Given
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductFqn("test.domain:test-product");
        deleteCommand.setDataProductVersionTag(null);

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    public void whenDeleteDataProductVersionWithOnlyTagThenReturnBadRequest() {
        // Given
        DataProductVersionDeleteCommandRes deleteCommand = new DataProductVersionDeleteCommandRes();
        deleteCommand.setDataProductFqn(null);
        deleteCommand.setDataProductVersionTag("v1.0.0");

        // When
        ResponseEntity<String> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/delete"),
                new HttpEntity<>(deleteCommand),
                String.class
        );

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    /**
     * Scenario: Publish stores a tag per additional remote
     * Given an approved data product with root repository and additional remotes keyed "infra-repo" and "app-repo"
     * When the client publishes a version with root tag "1.0.0" and additional tags for those keys
     * Then the version is persisted with those additional tags
     * And the publication result includes the additional tags
     */
    @Test
    public void whenPublishWithAdditionalTagsThenReturnThemOnResult() throws IOException {
        DataProductRes createdDataProduct = createApprovedProductWithAdditionalRepos(
                "test-publish-polyrepo",
                "infra-repo",
                "app-repo"
        );

        DataProductVersionRes version = newPublishVersion(createdDataProduct, "v1.0.0");
        version.setAdditionalTags(List.of(
                additionalTagRes("infra-repo", "1.0.0"),
                additionalTagRes("app-repo", "1.0.0")
        ));

        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(version);

        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        DataProductVersionRes published = response.getBody().getDataProductVersion();
        assertThat(published.getAdditionalTags()).hasSize(2);
        assertThat(published.getAdditionalTags())
                .extracting(DataProductVersionAdditionalTagRes::getRepositoryKey)
                .containsExactlyInAnyOrder("infra-repo", "app-repo");
        assertThat(published.getAdditionalTags())
                .extracting(DataProductVersionAdditionalTagRes::getTag)
                .containsOnly("1.0.0");
        assertThat(published.getAdditionalTags())
                .allSatisfy(tag -> {
                    assertThat(tag.getRepositoryKey()).isNotBlank();
                    assertThat(tag.getTag()).isNotBlank();
                });

        ResponseEntity<DataProductVersionRes> getResponse = rest.getForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/" + published.getUuid()),
                DataProductVersionRes.class
        );
        assertThat(getResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(getResponse.getBody().getAdditionalTags()).hasSize(2);
        assertThat(getResponse.getBody().getAdditionalTags())
                .extracting(DataProductVersionAdditionalTagRes::getRepositoryKey, DataProductVersionAdditionalTagRes::getTag)
                .containsExactlyInAnyOrder(
                        tuple("infra-repo", "1.0.0"),
                        tuple("app-repo", "1.0.0")
                );

        cleanupDataProduct(createdDataProduct.getUuid());
    }

    /**
     * Scenario: Mono-repo publish has no additional tags
     * Given an approved data product with only a root repository
     * When the client publishes a version with root tag "1.0.0" and no additional tags
     * Then the version is persisted with an empty additional tag collection
     * And behavior matches today's publish
     */
    @Test
    public void whenPublishMonoRepoThenAdditionalTagsAreEmpty() throws IOException {
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName("test-publish-monorepo-tags");
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:test-publish-monorepo-tags");
        dataProduct.setDisplayName("Mono Repo");
        dataProduct.setDescription("Mono");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        ResponseEntity<DataProductRes> dataProductResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        DataProductRes createdDataProduct = dataProductResponse.getBody();

        DataProductVersionRes version = newPublishVersion(createdDataProduct, "v1.0.0");
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(version);

        ResponseEntity<DataProductVersionPublishResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        DataProductVersionRes published = response.getBody().getDataProductVersion();
        assertThat(published.getAdditionalTags() == null || published.getAdditionalTags().isEmpty()).isTrue();

        cleanupDataProduct(createdDataProduct.getUuid());
    }

    /**
     * Scenario: Root tag remains unique; additional tag names are not
     * Given a version already uses additional tag "1.0.0" on "infra-repo"
     * When another version is published with a different root tag and additional tag "1.0.0" on "infra-repo"
     * Then the second publish succeeds
     */
    @Test
    public void whenSecondVersionReusesAdditionalTagNameThenSucceed() throws IOException {
        DataProductRes createdDataProduct = createApprovedProductWithAdditionalRepos(
                "test-publish-reuse-add-tag",
                "infra-repo",
                "app-repo"
        );

        DataProductVersionRes first = newPublishVersion(createdDataProduct, "v1.0.0");
        first.setContent(createMinimalDescriptorWithFqnAndVersion(createdDataProduct.getFqn(), "1.0.0"));
        first.setAdditionalTags(List.of(
                additionalTagRes("infra-repo", "1.0.0"),
                additionalTagRes("app-repo", "1.0.0")
        ));
        DataProductVersionPublishCommandRes firstCommand = new DataProductVersionPublishCommandRes();
        firstCommand.setDataProductVersion(first);
        ResponseEntity<DataProductVersionPublishResultRes> firstResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(firstCommand),
                DataProductVersionPublishResultRes.class
        );
        assertThat(firstResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        DataProductVersionRes second = newPublishVersion(createdDataProduct, "v1.1.0");
        second.setContent(createMinimalDescriptorWithFqnAndVersion(createdDataProduct.getFqn(), "1.1.0"));
        second.setAdditionalTags(List.of(
                additionalTagRes("infra-repo", "1.0.0"),
                additionalTagRes("app-repo", "1.1.0")
        ));
        DataProductVersionPublishCommandRes secondCommand = new DataProductVersionPublishCommandRes();
        secondCommand.setDataProductVersion(second);
        ResponseEntity<DataProductVersionPublishResultRes> secondResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(secondCommand),
                DataProductVersionPublishResultRes.class
        );

        assertThat(secondResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(secondResponse.getBody().getDataProductVersion().getAdditionalTags())
                .filteredOn(t -> "infra-repo".equals(t.getRepositoryKey()))
                .extracting(DataProductVersionAdditionalTagRes::getTag)
                .containsExactly("1.0.0");

        cleanupDataProduct(createdDataProduct.getUuid());
    }

    /**
     * Scenario: Documentation update does not change additional tags
     * Given a published version with additional tags
     * When the client updates name and description
     * Then additional tags are unchanged
     */
    @Test
    public void whenUpdateDocumentationFieldsThenAdditionalTagsUnchanged() throws IOException {
        DataProductRes createdDataProduct = createApprovedProductWithAdditionalRepos(
                "test-publish-docs-add-tags",
                "infra-repo",
                "app-repo"
        );

        DataProductVersionRes version = newPublishVersion(createdDataProduct, "v1.0.0");
        version.setAdditionalTags(List.of(
                additionalTagRes("infra-repo", "1.0.0"),
                additionalTagRes("app-repo", "1.0.0")
        ));
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(version);
        ResponseEntity<DataProductVersionPublishResultRes> publishResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
        DataProductVersionRes published = publishResponse.getBody().getDataProductVersion();

        DataProductVersionDocumentationFieldsRes updatedFields = new DataProductVersionDocumentationFieldsRes();
        updatedFields.setUuid(published.getUuid());
        updatedFields.setName("Updated Name");
        updatedFields.setDescription("Updated Description");
        updatedFields.setUpdatedBy("docs-user");
        DataProductVersionDocumentationFieldsUpdateCommandRes updateCommand =
                new DataProductVersionDocumentationFieldsUpdateCommandRes();
        updateCommand.setDataProductVersion(updatedFields);

        ResponseEntity<DataProductVersionDocumentationFieldsUpdateResultRes> updateResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/update-documentation-fields"),
                new HttpEntity<>(updateCommand),
                DataProductVersionDocumentationFieldsUpdateResultRes.class
        );

        assertThat(updateResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        DataProductVersionRes updated = updateResponse.getBody().getDataProductVersion();
        assertThat(updated.getName()).isEqualTo("Updated Name");
        assertThat(updated.getAdditionalTags()).hasSize(2);
        assertThat(updated.getAdditionalTags())
                .extracting(DataProductVersionAdditionalTagRes::getRepositoryKey)
                .containsExactlyInAnyOrder("infra-repo", "app-repo");

        cleanupDataProduct(createdDataProduct.getUuid());
    }

    private static JsonNode loadJsonResourceStatic(String path) throws IOException {
        java.io.File file = ResourceUtils.getFile("classpath:" + path);
        return staticObjectMapper.readTree(file);
    }

    /**
     * Creates a minimal valid DPDS descriptor with the given fullyQualifiedName.
     * The descriptor's info.fullyQualifiedName must match the DataProduct's FQN for publish to succeed.
     */
    private JsonNode createMinimalDescriptorWithFqn(String fqn) {
        JsonNode copy = minimalDescriptorContent.deepCopy();
        ((ObjectNode) copy.get("info")).put("fullyQualifiedName", fqn);
        return copy;
    }

    private JsonNode createMinimalDescriptorWithFqnAndVersion(String fqn, String version) {
        JsonNode copy = createMinimalDescriptorWithFqn(fqn);
        ((ObjectNode) copy.get("info")).put("version", version);
        return copy;
    }

    private DataProductVersionRes newPublishVersion(DataProductRes dataProduct, String tag) {
        DataProductVersionRes version = new DataProductVersionRes();
        version.setDataProduct(dataProduct);
        version.setName("Test Version " + tag);
        version.setDescription("Test Version Description");
        version.setTag(tag);
        version.setSpec("dpds");
        version.setSpecVersion("1.0.0");
        version.setCreatedBy("createdUser");
        version.setUpdatedBy("updatedUser");
        version.setContent(createMinimalDescriptorWithFqn(dataProduct.getFqn()));
        return version;
    }

    private DataProductRes createApprovedDataProduct(String domain, String name) {
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName(name);
        dataProduct.setDomain(domain);
        dataProduct.setFqn(domain + ":" + name);
        dataProduct.setDisplayName(name + " Display Name");
        dataProduct.setDescription("Test Description for " + name);
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);
        ResponseEntity<DataProductRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private ResponseEntity<DataProductVersionPublishResultRes> publish(DataProductVersionRes dataProductVersion) {
        DataProductVersionPublishCommandRes publishCommand = new DataProductVersionPublishCommandRes();
        publishCommand.setDataProductVersion(dataProductVersion);
        return rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/publish"),
                new HttpEntity<>(publishCommand),
                DataProductVersionPublishResultRes.class
        );
    }

    private void approveVersion(DataProductVersionRes dataProductVersion) {
        DataProductVersionApproveCommandRes approveCommand = new DataProductVersionApproveCommandRes();
        approveCommand.setDataProductVersion(dataProductVersion);
        ResponseEntity<DataProductVersionApproveResultRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCT_VERSIONS, "/approve"),
                new HttpEntity<>(approveCommand),
                DataProductVersionApproveResultRes.class
        );
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private DataProductVersionAdditionalTagRes additionalTagRes(String repositoryKey, String tag) {
        DataProductVersionAdditionalTagRes additionalTag = new DataProductVersionAdditionalTagRes();
        additionalTag.setRepositoryKey(repositoryKey);
        additionalTag.setTag(tag);
        return additionalTag;
    }

    private DataProductRes createApprovedProductWithAdditionalRepos(
            String name,
            String firstRepositoryKey,
            String secondRepositoryKey) {
        DataProductRes dataProduct = new DataProductRes();
        dataProduct.setName(name);
        dataProduct.setDomain("test-publish-domain");
        dataProduct.setFqn("test-publish-domain:" + name);
        dataProduct.setDisplayName(name + " Display");
        dataProduct.setDescription("Polyrepo product");
        dataProduct.setValidationState(DataProductValidationStateRes.APPROVED);

        DataProductRepoRes rootRepo = new DataProductRepoRes();
        rootRepo.setName(name + "-root");
        rootRepo.setExternalIdentifier("test-org/" + name + "-root");
        rootRepo.setDescriptorRootPath("/descriptors");
        rootRepo.setRemoteUrlHttp("https://github.com/test-org/" + name + "-root.git");
        rootRepo.setRemoteUrlSsh("git@github.com:test-org/" + name + "-root.git");
        rootRepo.setDefaultBranch("main");
        rootRepo.setProviderType(DataProductRepoProviderTypeRes.GITHUB);
        rootRepo.setProviderBaseUrl("https://github.com");
        rootRepo.setOwnerId("test-org");
        rootRepo.setOwnerType(DataProductRepoOwnerTypeRes.ORGANIZATION);
        dataProduct.setDataProductRepo(rootRepo);

        DataProductAdditionalRepoRes first = new DataProductAdditionalRepoRes();
        first.setRepositoryKey(firstRepositoryKey);
        first.setName(firstRepositoryKey);
        first.setExternalIdentifier("test-org/" + firstRepositoryKey);
        first.setRemoteUrlHttp("https://github.com/test-org/" + firstRepositoryKey + ".git");
        first.setRemoteUrlSsh("git@github.com:test-org/" + firstRepositoryKey + ".git");
        first.setDefaultBranch("main");
        first.setProviderType(DataProductRepoProviderTypeRes.GITHUB);
        first.setProviderBaseUrl("https://github.com");
        first.setOwnerId("test-org");
        first.setOwnerType(DataProductRepoOwnerTypeRes.ORGANIZATION);

        DataProductAdditionalRepoRes second = new DataProductAdditionalRepoRes();
        second.setRepositoryKey(secondRepositoryKey);
        second.setName(secondRepositoryKey);
        second.setExternalIdentifier("test-org/" + secondRepositoryKey);
        second.setRemoteUrlHttp("https://github.com/test-org/" + secondRepositoryKey + ".git");
        second.setRemoteUrlSsh("git@github.com:test-org/" + secondRepositoryKey + ".git");
        second.setDefaultBranch("main");
        second.setProviderType(DataProductRepoProviderTypeRes.GITHUB);
        second.setProviderBaseUrl("https://github.com");
        second.setOwnerId("test-org");
        second.setOwnerType(DataProductRepoOwnerTypeRes.ORGANIZATION);

        dataProduct.setAdditionalDataProductRepos(Arrays.asList(first, second));

        ResponseEntity<DataProductRes> createResponse = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProduct),
                DataProductRes.class
        );
        assertThat(createResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return createResponse.getBody();
    }

    private JsonNode loadJsonResource(String path) throws IOException {
        java.io.File file = ResourceUtils.getFile("classpath:" + path);
        return objectMapper.readTree(file);
    }

    private void cleanupDataProduct(String uuid) {
        try {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + uuid));
        } catch (Exception e) {
            // Ignore cleanup errors in tests
        }
    }
}
