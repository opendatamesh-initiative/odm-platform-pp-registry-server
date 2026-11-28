package org.opendatamesh.platform.pp.registry.rest.v2.controllers;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoProviderType;
import org.opendatamesh.platform.git.exceptions.GitOperationException;
import org.opendatamesh.platform.git.git.GitOperation;
import org.opendatamesh.platform.git.model.Commit;
import org.opendatamesh.platform.git.model.Repository;
import org.opendatamesh.platform.git.model.RepositoryPointer;
import org.opendatamesh.platform.git.model.Tag;
import org.opendatamesh.platform.git.model.RepositoryPointerBranch;
import org.opendatamesh.platform.git.model.RepositoryPointerCommit;
import org.opendatamesh.platform.git.provider.GitProvider;
import org.opendatamesh.platform.pp.registry.rest.v2.RegistryApplicationIT;
import org.opendatamesh.platform.pp.registry.rest.v2.RoutesV2;
import org.opendatamesh.platform.pp.registry.rest.v2.mocks.GitProviderFactoryMock;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductAdditionalRepoRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoOwnerTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoProviderTypeRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRepoRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.DataProductRes;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.dataproduct.repository.TagRes;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

public class DataProductDescriptorControllerIT extends RegistryApplicationIT {

    private static final String BASE_COMMIT = "0123456789abcdef0123456789abcdef01234567";

    @Autowired
    private GitProviderFactoryMock gitProviderFactoryMock;

    private GitProvider mockGitProvider;
    private GitOperation mockGitOperation;

    @BeforeEach
    void setUp() {
        // Create fresh mocks for each test
        mockGitProvider = Mockito.mock(GitProvider.class);
        mockGitOperation = Mockito.mock(GitOperation.class);

        // GitOperation is now obtained from GitProvider, so stub the provider to return our mock
        when(mockGitProvider.gitOperation()).thenReturn(mockGitOperation);

        gitProviderFactoryMock.setMockGitProvider(mockGitProvider);
    }

    @AfterEach
    void tearDown() {
        // Reset mocks
        Mockito.reset(mockGitProvider, mockGitOperation);

        // Reset mock factories
        gitProviderFactoryMock.reset();
    }

    private void setupMockForNonExistentDataProduct() {
        // For non-existent data products, the real service will throw NotFoundException
        // when trying to find the data product via dataProductsService.findOne()
        // No additional setup needed as the service will handle this naturally
    }

    private void setupMockForRepositoryNotFound() {
        // Configure the mock GitProvider to return empty Optional for repository not found
        when(mockGitProvider.getRepository(anyString(), anyString())).thenReturn(Optional.empty());
    }

    private void setupMockGitOperationForRead()  {
        setupMockGitOperationForRead("Test Data Product", "A test data product");
    }

    private void setupMockGitOperationForRead(String productName, String productDescription)  {
        try {
            // Create a real temporary directory with a real descriptor file
            File mockRepoDir = Files.createTempDirectory("mock-repo-").toFile();
            File descriptorFile = new File(mockRepoDir, "data-product-descriptor.json");

            // Write the mock descriptor content to the file
            String descriptorJson = String.format("""
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "%s",
                            "version": "1.0.0",
                            "description": "%s"
                        }
                    }
                    """, productName, productDescription);
            Files.writeString(descriptorFile.toPath(), descriptorJson, StandardCharsets.UTF_8);

            doAnswer(invocation -> {
                invocation.getArgument(2, Consumer.class).accept(mockRepoDir);
                return null;
            }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));
        } catch (IOException e) {
            throw new GitOperationException("Failed to create mock repository", e);
        }
    }

    private void setupMockGitOperationForWrite() throws IOException, GitOperationException {
        // Create a real temporary directory for file operations
        File mockRepoDir = Files.createTempDirectory("mock-repo-write-").toFile();
        doAnswer(invocation -> {
            invocation.getArgument(1, Consumer.class).accept(mockRepoDir);
            return null;
        }).when(mockGitOperation).initRepository(any(Repository.class), any(Consumer.class));
        doAnswer(invocation -> {
            invocation.getArgument(2, Consumer.class).accept(mockRepoDir);
            return null;
        }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));
        doNothing().when(mockGitOperation).addFiles(any(File.class), anyList());
        doNothing().when(mockGitOperation).commit(any(File.class), any(Commit.class));
        doNothing().when(mockGitOperation).pushBranch(any(File.class), anyString());
        when(mockGitOperation.isWorkingTreeClean(any(File.class))).thenReturn(false);
        when(mockGitOperation.getHeadSha(any(File.class), anyString())).thenReturn(BASE_COMMIT);
    }

    private void setupMockGitOperationForWriteWithNoChanges() throws IOException, GitOperationException {
        // Create a real temporary directory for file operations
        // Simulates the case where the written descriptor is identical to the one in the repository:
        // the working tree is clean after staging, and commit would fail with "No changes to commit"
        File mockRepoDir = Files.createTempDirectory("mock-repo-write-").toFile();
        doAnswer(invocation -> {
            invocation.getArgument(2, Consumer.class).accept(mockRepoDir);
            return null;
        }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));
        doNothing().when(mockGitOperation).addFiles(any(File.class), anyList());
        when(mockGitOperation.isWorkingTreeClean(any(File.class))).thenReturn(true);
        when(mockGitOperation.getHeadSha(any(File.class), anyString())).thenReturn(BASE_COMMIT);
        doThrow(new GitOperationException("commit", "No changes to commit. Working tree is clean."))
                .when(mockGitOperation).commit(any(File.class), any(Commit.class));
    }


    private DataProductRes createAndSaveTestDataProduct(String name, String externalIdentifier, String ownerId, DataProductRepoProviderType providerType) {
        // Setup test data product resource
        DataProductRes dataProductRes = new DataProductRes();
        dataProductRes.setName(name);
        dataProductRes.setDomain("test-domain");
        dataProductRes.setFqn("test-domain/" + name.toLowerCase().replace(" ", "-"));
        dataProductRes.setDisplayName("Test Display Name");
        dataProductRes.setDescription("Test Description");

        // Setup test data product repo resource
        DataProductRepoRes dataProductRepoRes = new DataProductRepoRes();
        dataProductRepoRes.setExternalIdentifier(externalIdentifier);
        dataProductRepoRes.setName(name + " Repository");
        dataProductRepoRes.setDescription("Test repository description");
        dataProductRepoRes.setDescriptorRootPath("data-product-descriptor.json");
        dataProductRepoRes.setRemoteUrlHttp(providerType == DataProductRepoProviderType.GITHUB ?
                "https://github.com/" + externalIdentifier + ".git" :
                "https://gitlab.com/" + externalIdentifier + ".git");
        dataProductRepoRes.setRemoteUrlSsh(providerType == DataProductRepoProviderType.GITHUB ?
                "git@github.com:" + externalIdentifier + ".git" :
                "git@gitlab.com:" + externalIdentifier + ".git");
        dataProductRepoRes.setDefaultBranch("main");
        dataProductRepoRes.setProviderType(providerType == DataProductRepoProviderType.GITHUB ?
                DataProductRepoProviderTypeRes.GITHUB : DataProductRepoProviderTypeRes.GITLAB);
        dataProductRepoRes.setProviderBaseUrl(providerType == DataProductRepoProviderType.GITHUB ? "https://github.com" : "https://gitlab.com");
        dataProductRepoRes.setOwnerId(ownerId);
        dataProductRepoRes.setOwnerType(DataProductRepoOwnerTypeRes.ORGANIZATION);

        dataProductRes.setDataProductRepo(dataProductRepoRes);

        // Create via REST endpoint
        ResponseEntity<DataProductRes> response = rest.postForEntity(
                apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProductRes),
                DataProductRes.class
        );

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    @Test
    void whenGetDescriptorWithCommitThenAssertSuccess() throws IOException, GitOperationException {
        // Given
        String testCommit = "abc123def456";

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Test Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository with descriptor content
            setupMockGitOperationForRead();

            // The real service will use the mocked GitOperation to get repository content

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");
            mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
            mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
            mockRepository.setDefaultBranch("main");

            // Mock GitProvider behavior
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            HttpEntity<String> entity = new HttpEntity<>(headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor?commit=" + testCommit;
            ResponseEntity<JsonNode> response = rest.exchange(url, HttpMethod.GET, entity, JsonNode.class);

            // Then - simplified assertions
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().get("info").get("name").asText()).isEqualTo("Test Data Product");

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenGetDescriptorWithNonExistentUuidThenAssertNotFound() {
        // Given
        String testUuid = "non-existent-uuid";

        // Setup mock for non-existent data product
        setupMockForNonExistentDataProduct();

        // The real service will handle non-existent data products naturally

        // Setup headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");
        HttpEntity<String> entity = new HttpEntity<>(headers);

        // When
        String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
        ResponseEntity<String> response = rest.exchange(url, HttpMethod.GET, entity, String.class);

        // Then - should return 404 error when descriptor is not found (controller throws BadRequestException)
        assertThat(response.getStatusCode().value()).isEqualTo(404);

        // Service is mocked, no need to verify GitProvider interactions
    }

    @Test
    void whenGetDescriptorWithUsernameAndTokenThenAssertSuccess() throws IOException, GitOperationException {
        // Given

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Test Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository with descriptor content
            setupMockGitOperationForRead();

            // The real service will use the mocked GitOperation to get repository content

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");
            mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
            mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
            mockRepository.setDefaultBranch("main");

            // Mock GitProvider behavior
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers with username and token
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-username", "testuser");
            headers.set("x-odm-gpauth-param-token", "test-token");
            HttpEntity<String> entity = new HttpEntity<>(headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<JsonNode> response = rest.exchange(url, HttpMethod.GET, entity, JsonNode.class);

            // Then - simplified assertions
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().get("info").get("name").asText()).isEqualTo("Test Data Product");

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenGetDescriptorWithMultipleParametersThenAssertTagTakesPrecedence() throws IOException, GitOperationException {
        // Given
        String testTag = "v1.0.0";
        String testBranch = "main";
        String testCommit = "abc123def456";

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Test Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository with descriptor content
            setupMockGitOperationForRead();

            // The real service will use the mocked GitOperation to get repository content

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");
            mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
            mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
            mockRepository.setDefaultBranch("main");

            // Mock GitProvider behavior
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            HttpEntity<String> entity = new HttpEntity<>(headers);

            // When - tag should take precedence over branch and commit
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor?tag=" + testTag +
                    "&branch=" + testBranch + "&commit=" + testCommit;
            ResponseEntity<JsonNode> response = rest.exchange(url, HttpMethod.GET, entity, JsonNode.class);

            // Then - simplified assertions
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().get("info").get("name").asText()).isEqualTo("Test Data Product");

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenGetDescriptorWithGitLabProviderThenAssertSuccess() throws IOException, GitOperationException {
        // Given

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("GitLab Data Product", "gitlab-repo-id", "gitlab-owner-id", DataProductRepoProviderType.GITLAB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository with GitLab-specific descriptor content
            setupMockGitOperationForRead("GitLab Data Product", "A GitLab data product");

            // The real service will use the mocked GitOperation to get repository content

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("gitlab-repo-id");
            mockRepository.setName("gitlab-repo");
            mockRepository.setCloneUrlHttp("https://gitlab.com/gitlab-owner/gitlab-repo.git");
            mockRepository.setCloneUrlSsh("git@gitlab.com:gitlab-owner/gitlab-repo.git");
            mockRepository.setDefaultBranch("main");

            // Mock GitProvider behavior - this simulates the getGitProvider() method in the service
            when(mockGitProvider.getRepository("gitlab-repo-id", "gitlab-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "gitlab-token");
            HttpEntity<String> entity = new HttpEntity<>(headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<JsonNode> response = rest.exchange(url, HttpMethod.GET, entity, JsonNode.class);

            // Then - simplified assertions
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().get("info").get("name").asText()).isEqualTo("GitLab Data Product");

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenGetDescriptorWithNonExistentRepositoryThenAssertBadRequest() {
        // Given
        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Test Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock for repository not found scenario
            setupMockForRepositoryNotFound();

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            HttpEntity<String> entity = new HttpEntity<>(headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<String> response = rest.exchange(url, HttpMethod.GET, entity, String.class);

            // Then - should return 400 error when repository is not found
            assertThat(response.getStatusCode().value()).isEqualTo(400);
            assertThat(response.getBody()).contains("No remote repository was found");

            // Using real service implementation with mocked Git providers
        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    // ==================== POST /{uuid}/descriptor Tests ====================

    @Test
    void whenInitDescriptorWithNewRepositoryThenAssertSuccess() throws IOException, GitOperationException {
        // Given

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("New Data Product", "new-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository for init scenario
            setupMockGitOperationForWrite();

            // The factory mock will handle the repository content retrieval

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("new-repo-id");
            mockRepository.setName("new-repo");

            // Mock GitProvider behavior for init scenario
            when(mockGitProvider.getRepository("new-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "New Data Product",
                            "version": "1.0.0",
                            "description": "A newly initialized data product"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.POST, entity, Void.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenInitDescriptorWithExistingRepositoryThenAssertSuccess() throws IOException, GitOperationException {
        // Given

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Existing Data Product", "existing-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository for existing repo scenario
            setupMockGitOperationForWrite();

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("existing-repo-id");
            mockRepository.setName("existing-repo");

            // Mock GitProvider behavior for existing repo scenario
            when(mockGitProvider.getRepository("existing-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Existing Data Product",
                            "version": "1.0.0",
                            "description": "A data product with existing repository"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.POST, entity, Void.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenInitDescriptorWithNonExistentDataProductThenAssertNotFound() {
        // Given
        String testUuid = "non-existent-uuid";

        // Setup mock for non-existent data product
        setupMockForNonExistentDataProduct();

        // The real service will handle non-existent data products naturally

        // Setup headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String descriptorContent = """
                {
                    "dataProductDescriptor": "1.0.0",
                    "info": {
                        "name": "Test Data Product",
                        "version": "1.0.0",
                        "description": "A test data product"
                    }
                }
                """;
        HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

        // When
        String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
        ResponseEntity<String> response = rest.exchange(url, HttpMethod.POST, entity, String.class);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Service is mocked, no need to verify GitProvider interactions
    }

    @Test
    void whenInitDescriptorWithGitLabProviderThenAssertSuccess() throws IOException, GitOperationException {
        // Given

        // Create and save test data product with GitLab provider
        DataProductRes testDataProduct = createAndSaveTestDataProduct("GitLab Data Product", "gitlab-repo-id", "gitlab-owner-id", DataProductRepoProviderType.GITLAB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository for GitLab init scenario
            setupMockGitOperationForWrite();

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("gitlab-repo-id");
            mockRepository.setName("gitlab-repo");

            // Mock GitProvider behavior
            when(mockGitProvider.getRepository("gitlab-repo-id", "gitlab-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "gitlab-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Test Data Product",
                            "version": "1.0.0",
                            "description": "A test data product"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.POST, entity, Void.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenInitDescriptorWithCustomBranchThenAssertSuccess() throws IOException, GitOperationException {
        // Given - create test data product with default branch "main"
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Branch Data Product", "branch-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWrite();

            Repository mockRepository = new Repository();
            mockRepository.setId("branch-repo-id");
            mockRepository.setName("branch-repo");

            when(mockGitProvider.getRepository("branch-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Branch Data Product",
                            "version": "1.0.0",
                            "description": "Initialized in custom branch"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When - pass custom branch parameter
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor?branch=feature-x";
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.POST, entity, Void.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

            // Verify getRepositoryContent was invoked with RepositoryPointerBranch for feature-x
            ArgumentCaptor<RepositoryPointer> pointerCaptor = ArgumentCaptor.forClass(RepositoryPointer.class);
            verify(mockGitOperation).readRepository(any(Repository.class), pointerCaptor.capture(), any(Consumer.class));
            RepositoryPointer capturedPointer = pointerCaptor.getValue();
            assertThat(capturedPointer).isInstanceOf(RepositoryPointerBranch.class);
            assertThat(((RepositoryPointerBranch) capturedPointer).getName()).isEqualTo("feature-x");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    /**
     * Verifies that init descriptor runs the required git operation sequence so
     * that
     * the remote is updated. Required sequence: (1) readRepository, (2) addFiles,
     * (3) commit, (4) push. Push must run after commit;
     */
    @Test
    void whenInitDescriptorThenGitOperationsAreInSequenceReadRepositoryAddFilesCommitPush()
            throws IOException, GitOperationException {
        // Given
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Sequence Init Product", "seq-repo-id",
                "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWrite();

            Repository mockRepository = new Repository();
            mockRepository.setId("seq-repo-id");
            mockRepository.setName("seq-repo");
            when(mockGitProvider.getRepository("seq-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Sequence Init Product",
                            "version": "1.0.0",
                            "description": "Verifies git sequence"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When - POST init descriptor
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.POST, entity, Void.class);

            // Then - success and git sequence: addFiles -> commit -> push (after
            // readRepository)
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            InOrder order = inOrder(mockGitOperation);
            order.verify(mockGitOperation).addFiles(any(File.class), anyList());
            order.verify(mockGitOperation).commit(any(File.class), any(Commit.class));
            order.verify(mockGitOperation).pushBranch(any(File.class), eq("main"));
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    // ==================== PUT /{uuid}/descriptor Tests ====================

    @Test
    void whenModifyDescriptorThenAssertSuccess() throws IOException, GitOperationException {
        // Given
        String testBranch = "main";
        String testCommitMessage = "Update descriptor";
        String testBaseCommit = BASE_COMMIT;

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Updated Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        // Setup mock repository for update scenario
        setupMockGitOperationForWrite();

        // Mock repository
        Repository mockRepository = new Repository();
        mockRepository.setId("test-repo-id");
        mockRepository.setName("test-repo");

        // Mock GitProvider behavior
        when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

        // Setup headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String descriptorContent = """
                {
                    "dataProductDescriptor": "1.0.0",
                    "info": {
                        "name": "Test Data Product",
                        "version": "1.0.0",
                        "description": "A test data product"
                    }
                }
                """;
        HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

        // When
        String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
        ResponseEntity<Void> response = rest.exchange(url, HttpMethod.PUT, entity, Void.class);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

        // Using real service implementation with mocked Git providers

        // Cleanup via REST endpoint
        rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
    }

    /**
     * Verifies that update descriptor runs the required git operation sequence so
     * that
     * the remote is updated. Required sequence: (1) readRepository, (2) addFiles,
     * (3) commit, (4) push. Push must run after commit;
     */
    @Test
    void whenUpdateDescriptorThenGitOperationsAreInSequenceReadRepositoryAddFilesCommitPush()
            throws IOException, GitOperationException {
        // Given
        String testBranch = "main";
        String testCommitMessage = "Update descriptor";
        String testBaseCommit = BASE_COMMIT;

        DataProductRes testDataProduct = createAndSaveTestDataProduct("Sequence Update Product", "seq-update-repo-id",
                "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWrite();

            Repository mockRepository = new Repository();
            mockRepository.setId("seq-update-repo-id");
            mockRepository.setName("seq-update-repo");
            when(mockGitProvider.getRepository("seq-update-repo-id", "test-owner-id"))
                    .thenReturn(Optional.of(mockRepository));

            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Sequence Update Product",
                            "version": "1.0.0",
                            "description": "Verifies git sequence"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When - PUT update descriptor
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                    "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.PUT, entity, Void.class);

            // Then - success and git sequence: addFiles -> commit -> push (after
            // readRepository)
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            InOrder order = inOrder(mockGitOperation);
            order.verify(mockGitOperation).addFiles(any(File.class), anyList());
            order.verify(mockGitOperation).commit(any(File.class), any(Commit.class));
            order.verify(mockGitOperation).pushBranch(any(File.class), eq("main"));
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorWithNonExistentDataProductThenAssertNotFound() {
        // Given
        String testUuid = "non-existent-uuid";
        String testBranch = "main";
        String testCommitMessage = "Update descriptor";
        String testBaseCommit = BASE_COMMIT;

        // Setup mock for non-existent data product
        setupMockForNonExistentDataProduct();

        // The real service will handle non-existent data products naturally

        // Setup headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String descriptorContent = """
                {
                    "dataProductDescriptor": "1.0.0",
                    "info": {
                        "name": "Test Data Product",
                        "version": "1.0.0",
                        "description": "A test data product"
                    }
                }
                """;
        HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

        // When
        String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
        ResponseEntity<String> response = rest.exchange(url, HttpMethod.PUT, entity, String.class);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        // Service is mocked, no need to verify GitProvider interactions
    }

    @Test
    void whenModifyDescriptorWithoutRequiredParametersThenAssertBadRequest() {
        // Given

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Test Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Test Data Product",
                            "version": "1.0.0",
                            "description": "A test data product"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);
            String baseUrl = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";

            // When / Then - each required parameter missing or blank is rejected before cloning
            assertPutDescriptorBadRequest(baseUrl, entity, "branch");
            assertPutDescriptorBadRequest(baseUrl + "?commitMessage=msg&baseCommit=" + BASE_COMMIT, entity, "branch");
            assertPutDescriptorBadRequest(baseUrl + "?branch=main&commitMessage=&baseCommit=" + BASE_COMMIT, entity,
                    "commitMessage");
            assertPutDescriptorBadRequest(baseUrl + "?branch=main&commitMessage=msg", entity, "baseCommit");
            assertPutDescriptorBadRequest(baseUrl + "?branch=main&commitMessage=msg&baseCommit=", entity, "baseCommit");

            verify(mockGitProvider, never()).getRepository(anyString(), anyString());
            verify(mockGitOperation, never()).readRepository(any(Repository.class), any(RepositoryPointer.class),
                    any(Consumer.class));
        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorWithGitLabProviderThenAssertSuccess() throws IOException, GitOperationException {
        // Given
        String testBranch = "main";
        String testCommitMessage = "Update GitLab descriptor";
        String testBaseCommit = BASE_COMMIT;

        // Create and save test data product with GitLab provider
        DataProductRes testDataProduct = createAndSaveTestDataProduct("GitLab Updated Product", "gitlab-repo-id", "gitlab-owner-id", DataProductRepoProviderType.GITLAB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository for GitLab update scenario
            setupMockGitOperationForWrite();

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("gitlab-repo-id");
            mockRepository.setName("gitlab-repo");

            // Mock GitProvider behavior
            when(mockGitProvider.getRepository("gitlab-repo-id", "gitlab-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "gitlab-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Test Data Product",
                            "version": "1.0.0",
                            "description": "A test data product"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                    "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.PUT, entity, Void.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorWithUsernameAndTokenThenAssertSuccess() throws IOException, GitOperationException {
        // Given
        String testBranch = "main";
        String testCommitMessage = "Update descriptor with username";
        String testBaseCommit = BASE_COMMIT;

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Username Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock repository for username update scenario
            setupMockGitOperationForWrite();

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");

            // Mock GitProvider behavior
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers with username and token
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-username", "testuser");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Test Data Product",
                            "version": "1.0.0",
                            "description": "A test data product"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                    "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
            ResponseEntity<Void> response = rest.exchange(url, HttpMethod.PUT, entity, Void.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);

            // Using real service implementation with mocked Git providers

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorWithNonExistentRepositoryThenAssertBadRequest() {
        // Given
        String testBranch = "main";
        String testCommitMessage = "Update descriptor";
        String testBaseCommit = BASE_COMMIT;

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Test Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock for repository not found scenario
            setupMockForRepositoryNotFound();

            // The real service will handle repository not found scenarios naturally

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.setContentType(MediaType.APPLICATION_JSON);
            String descriptorContent = """
                    {
                        "dataProductDescriptor": "1.0.0",
                        "info": {
                            "name": "Test Data Product",
                            "version": "1.0.0",
                            "description": "A test data product"
                        }
                    }
                    """;
            HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                    "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
            ResponseEntity<String> response = rest.exchange(url, HttpMethod.PUT, entity, String.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).contains("No remote repository was found");

            // Using real service implementation with mocked Git providers
        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorWithNoChangesThenAssertNoOpSuccess() throws IOException, GitOperationException {
        // Given
        String testBranch = "main";
        String testCommitMessage = "Update descriptor";
        String testBaseCommit = BASE_COMMIT;

        // Create and save test data product
        DataProductRes testDataProduct = createAndSaveTestDataProduct("No Changes Data Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        // Setup mock: commit throws GitOperationException when there are no changes to commit
        setupMockGitOperationForWriteWithNoChanges();

        // Mock repository
        Repository mockRepository = new Repository();
        mockRepository.setId("test-repo-id");
        mockRepository.setName("test-repo");

        // Mock GitProvider behavior
        when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

        // Setup headers
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");
        headers.setContentType(MediaType.APPLICATION_JSON);
        String descriptorContent = """
                {
                    "dataProductDescriptor": "1.0.0",
                    "info": {
                        "name": "Test Data Product",
                        "version": "1.0.0",
                        "description": "A test data product"
                    }
                }
                """;
        HttpEntity<String> entity = new HttpEntity<>(descriptorContent, headers);

        // When
        String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor" +
                "?branch=" + testBranch + "&commitMessage=" + testCommitMessage + "&baseCommit=" + testBaseCommit;
        ResponseEntity<String> response = rest.exchange(url, HttpMethod.PUT, entity, String.class);

        // Then - identical content is a no-op: nothing is committed or pushed
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        verify(mockGitOperation, never()).commit(any(File.class), any(Commit.class));
        verify(mockGitOperation, never()).pushBranch(any(File.class), anyString());

        // Using real service implementation with mocked Git providers
        // Cleanup via REST endpoint
        rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
    }

    // ==================== POST /{uuid}/repository/tags Tests ====================

    @Test
    void whenCreateTagWithValidParametersThenReturnCreatedTag() throws Exception {
        // Given
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Test Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock for GitOperation
            setupMockGitOperationForTagCreation("abc123def456");

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");
            mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
            mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
            mockRepository.setDefaultBranch("main");
            mockRepository.setOwnerId("test-owner-id");

            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.set("x-odm-gpauth-param-username", "testuser");

            // Create tag request
            TagRes tagRequest = new TagRes();
            tagRequest.setName("v1.0.0");
            tagRequest.setMessage("Release version 1.0.0");
            tagRequest.setCommitHash("abc123def456");

            HttpEntity<TagRes> entity = new HttpEntity<>(tagRequest, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags";
            ResponseEntity<TagRes> response = rest.exchange(url, HttpMethod.POST, entity, TagRes.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getName()).isEqualTo("v1.0.0");
            assertThat(response.getBody().getMessage()).isEqualTo("Release version 1.0.0");
            assertThat(response.getBody().getCommitHash()).isEqualTo("abc123def456");

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateTagWithBranchNameThenReturnCreatedTag() throws Exception {
        // Given
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Branch Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock for GitOperation - when branchName is provided, it should get the latest commit SHA
            setupMockGitOperationForTagCreationWithBranch("develop", "xyz789abc123");

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");
            mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
            mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
            mockRepository.setDefaultBranch("main");
            mockRepository.setOwnerId("test-owner-id");

            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.set("x-odm-gpauth-param-username", "testuser");

            // Create tag request with branch name
            TagRes tagRequest = new TagRes();
            tagRequest.setName("v1.1.0");
            tagRequest.setMessage("Release version 1.1.0");
            tagRequest.setBranchName("develop");

            HttpEntity<TagRes> entity = new HttpEntity<>(tagRequest, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags";
            ResponseEntity<TagRes> response = rest.exchange(url, HttpMethod.POST, entity, TagRes.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getName()).isEqualTo("v1.1.0");
            assertThat(response.getBody().getMessage()).isEqualTo("Release version 1.1.0");
            assertThat(response.getBody().getBranchName()).isEqualTo("develop");

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateLightweightTagThenReturnCreatedTag() throws Exception {
        // Given
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Lightweight Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            // Setup mock for GitOperation - lightweight tag (no message)
            setupMockGitOperationForTagCreation("main-commit-sha");

            // Mock repository
            Repository mockRepository = new Repository();
            mockRepository.setId("test-repo-id");
            mockRepository.setName("test-repo");
            mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
            mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
            mockRepository.setDefaultBranch("main");
            mockRepository.setOwnerId("test-owner-id");

            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(mockRepository));

            // Setup headers
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.set("x-odm-gpauth-param-username", "testuser");

            // Create lightweight tag request (no message)
            TagRes tagRequest = new TagRes();
            tagRequest.setName("v1.0.0-beta");

            HttpEntity<TagRes> entity = new HttpEntity<>(tagRequest, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags";
            ResponseEntity<TagRes> response = rest.exchange(url, HttpMethod.POST, entity, TagRes.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody()).isNotNull();
            assertThat(response.getBody().getName()).isEqualTo("v1.0.0-beta");
            // Lightweight tag has no message
            assertThat(response.getBody().getMessage()).isNull();

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateTagWithNonExistentDataProductThenReturnNotFound() {
        // Given
        String nonExistentId = "non-existent-id";

        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");

        TagRes tagRequest = new TagRes();
        tagRequest.setName("v1.0.0");

        HttpEntity<TagRes> entity = new HttpEntity<>(tagRequest, headers);

        // When
        String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + nonExistentId + "/repository/tags";
        ResponseEntity<String> response = rest.exchange(url, HttpMethod.POST, entity, String.class);

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void whenCreateTagWithoutTagNameThenReturnBadRequest() {
        // Given
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag No Name Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");

            // Create tag request without tagName
            TagRes tagRequest = new TagRes();
            tagRequest.setMessage("Release message");
            // tagName is missing

            HttpEntity<TagRes> entity = new HttpEntity<>(tagRequest, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags";
            ResponseEntity<String> response = rest.exchange(url, HttpMethod.POST, entity, String.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).contains("Missing tag name");

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateTagWithEmptyTagNameThenReturnBadRequest() {
        // Given
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Empty Name Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");

            // Create tag request with empty tagName
            TagRes tagRequest = new TagRes();
            tagRequest.setName(""); // Empty tag name
            tagRequest.setMessage("Release message");

            HttpEntity<TagRes> entity = new HttpEntity<>(tagRequest, headers);

            // When
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags";
            ResponseEntity<String> response = rest.exchange(url, HttpMethod.POST, entity, String.class);

            // Then
            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).contains("Missing tag name");

        } finally {
            // Cleanup via REST endpoint
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    /**
     * Scenario: Omit repository key uses the root repository
     * Given a data product with root and additional remotes
     * When the client lists or creates tags without repositoryKey
     * Then Git operations use the root pointer
     */
    @Test
    void whenCreateTagWithoutRepositoryKeyThenUseRootRepository() throws Exception {
        DataProductRes testDataProduct = createAndSaveTestDataProductWithAdditionalRepo(
                "Tag Root Target Product",
                "root-repo-id",
                "infra-repo-id",
                "infra-repo",
                "test-owner-id"
        );
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForTagCreation("abc123def456");

            Repository rootRepository = new Repository();
            rootRepository.setId("root-repo-id");
            rootRepository.setName("root-repo");
            rootRepository.setCloneUrlHttp("https://github.com/test-owner/root-repo-id.git");
            rootRepository.setCloneUrlSsh("git@github.com:test-owner/root-repo-id.git");
            rootRepository.setDefaultBranch("main");
            rootRepository.setOwnerId("test-owner-id");
            when(mockGitProvider.getRepository("root-repo-id", "test-owner-id")).thenReturn(Optional.of(rootRepository));

            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.set("x-odm-gpauth-param-username", "testuser");

            TagRes tagRequest = new TagRes();
            tagRequest.setName("v1.0.0");
            tagRequest.setCommitHash("abc123def456");

            ResponseEntity<TagRes> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags",
                    HttpMethod.POST,
                    new HttpEntity<>(tagRequest, headers),
                    TagRes.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            verify(mockGitProvider).getRepository("root-repo-id", "test-owner-id");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    /**
     * Scenario: Repository key selects an additional remote
     * Given a data product with additional remote "infra-repo"
     * When the client lists or creates tags with repositoryKey "infra-repo"
     * Then Git operations use that additional pointer's provider and URLs
     */
    @Test
    void whenCreateTagWithRepositoryKeyThenUseAdditionalRepository() throws Exception {
        DataProductRes testDataProduct = createAndSaveTestDataProductWithAdditionalRepo(
                "Tag Additional Target Product",
                "root-repo-id",
                "infra-repo-id",
                "infra-repo",
                "test-owner-id"
        );
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForTagCreation("abc123def456");

            Repository additionalRepository = new Repository();
            additionalRepository.setId("infra-repo-id");
            additionalRepository.setName("infra-repo");
            additionalRepository.setCloneUrlHttp("https://github.com/test-owner/infra-repo-id.git");
            additionalRepository.setCloneUrlSsh("git@github.com:test-owner/infra-repo-id.git");
            additionalRepository.setDefaultBranch("main");
            additionalRepository.setOwnerId("test-owner-id");
            when(mockGitProvider.getRepository("infra-repo-id", "test-owner-id")).thenReturn(Optional.of(additionalRepository));

            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");
            headers.set("x-odm-gpauth-param-username", "testuser");

            TagRes tagRequest = new TagRes();
            tagRequest.setName("v1.0.0");
            tagRequest.setCommitHash("abc123def456");

            ResponseEntity<TagRes> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags?repositoryKey=infra-repo",
                    HttpMethod.POST,
                    new HttpEntity<>(tagRequest, headers),
                    TagRes.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            verify(mockGitProvider).getRepository("infra-repo-id", "test-owner-id");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    /**
     * Scenario: Unknown repository key is rejected
     * When the client lists tags with a repositoryKey that is not on the product
     * Then the request fails with a bad request
     */
    @Test
    void whenListTagsWithUnknownRepositoryKeyThenReturnBadRequest() {
        DataProductRes testDataProduct = createAndSaveTestDataProductWithAdditionalRepo(
                "Tag Unknown Key Product",
                "root-repo-id",
                "infra-repo-id",
                "infra-repo",
                "test-owner-id"
        );
        String testUuid = testDataProduct.getUuid();

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("x-odm-gpauth-type", "PAT");
            headers.set("x-odm-gpauth-param-token", "test-token");

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags?repositoryKey=unknown-repo",
                    HttpMethod.GET,
                    new HttpEntity<>(headers),
                    String.class
            );

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).contains("No additional repository found with repository key: unknown-repo");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    // ==================== Descriptor edge cases ====================

    @Test
    void whenGetDescriptorWithoutReferenceThenUseDefaultBranch() {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Default Branch Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForRead();
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<JsonNode> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor",
                    HttpMethod.GET, new HttpEntity<>(authHeaders()), JsonNode.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            ArgumentCaptor<RepositoryPointer> pointerCaptor = ArgumentCaptor.forClass(RepositoryPointer.class);
            verify(mockGitOperation).readRepository(any(Repository.class), pointerCaptor.capture(), any(Consumer.class));
            assertThat(pointerCaptor.getValue()).isInstanceOf(RepositoryPointerBranch.class);
            assertThat(((RepositoryPointerBranch) pointerCaptor.getValue()).getName()).isEqualTo("main");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenGetDescriptorAndFileDoesNotExistThenAssertNotFound() throws IOException {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Missing Descriptor Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            File emptyRepoDir = Files.createTempDirectory("mock-repo-empty-").toFile();
            doAnswer(invocation -> {
                invocation.getArgument(2, Consumer.class).accept(emptyRepoDir);
                return null;
            }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor",
                    HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
            assertThat(response.getBody()).contains("Descriptor file not found");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenDescriptorIsSymlinkOutsideRepositoryThenAssertBadRequest() throws IOException {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Symlink Descriptor Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            File outsideFile = Files.createTempFile("outside-", ".json").toFile();
            Files.writeString(outsideFile.toPath(), "{\"secret\": true}");
            File repoDir = Files.createTempDirectory("mock-repo-symlink-").toFile();
            Files.createSymbolicLink(new File(repoDir, "data-product-descriptor.json").toPath(), outsideFile.toPath());
            doAnswer(invocation -> {
                invocation.getArgument(2, Consumer.class).accept(repoDir);
                return null;
            }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor",
                    HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(response.getBody()).doesNotContain("secret");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateDataProductWithTraversalDescriptorPathThenAssertBadRequest() {
        DataProductRes dataProductRes = new DataProductRes();
        dataProductRes.setName("Traversal Product");
        dataProductRes.setDomain("test-domain");
        dataProductRes.setFqn("test-domain/traversal-product");
        DataProductRepoRes repo = new DataProductRepoRes();
        repo.setExternalIdentifier("test-repo-id");
        repo.setName("Traversal Repository");
        repo.setDescriptorRootPath("../../etc/passwd");
        repo.setRemoteUrlHttp("https://github.com/test-repo-id.git");
        repo.setRemoteUrlSsh("git@github.com:test-repo-id.git");
        repo.setDefaultBranch("main");
        repo.setProviderType(DataProductRepoProviderTypeRes.GITHUB);
        repo.setProviderBaseUrl("https://github.com");
        repo.setOwnerId("test-owner-id");
        repo.setOwnerType(DataProductRepoOwnerTypeRes.ORGANIZATION);
        dataProductRes.setDataProductRepo(repo);

        ResponseEntity<String> response = rest.postForEntity(apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProductRes), String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("Descriptor root path");
    }

    @Test
    void whenDataProductHasNoRepositoryThenDescriptorEndpointsReturnBadRequest() {
        DataProductRes dataProductRes = new DataProductRes();
        dataProductRes.setName("No Repo Product");
        dataProductRes.setDomain("test-domain");
        dataProductRes.setFqn("test-domain/no-repo-product");
        ResponseEntity<DataProductRes> created = rest.postForEntity(apiUrl(RoutesV2.DATA_PRODUCTS),
                new HttpEntity<>(dataProductRes), DataProductRes.class);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String testUuid = created.getBody().getUuid();

        try {
            HttpHeaders headers = authHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<String> entity = new HttpEntity<>("{\"dataProductDescriptor\": \"1.0.0\"}", headers);
            String url = apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor";

            ResponseEntity<String> getResponse = rest.exchange(url, HttpMethod.GET, new HttpEntity<>(authHeaders()), String.class);
            ResponseEntity<String> postResponse = rest.exchange(url, HttpMethod.POST, entity, String.class);
            ResponseEntity<String> putResponse = rest.exchange(
                    url + "?branch=main&commitMessage=msg&baseCommit=" + BASE_COMMIT, HttpMethod.PUT, entity, String.class);

            for (ResponseEntity<String> response : java.util.List.of(getResponse, postResponse, putResponse)) {
                assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(response.getBody()).contains("Data product does not have an associated repository");
            }
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorWithStaleBaseCommitThenAssertConflict() throws IOException {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Stale Base Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWrite();
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor?branch=main&commitMessage=msg&baseCommit=stale",
                    HttpMethod.PUT, descriptorEntity(), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            verify(mockGitOperation, never()).pushBranch(any(File.class), anyString());
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenModifyDescriptorAndRemoteRejectsPushThenAssertConflict() throws IOException {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Rejected Push Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWrite();
            doThrow(new GitOperationException("pushBranch",
                    "Remote rejected update for refs/heads/main: REJECTED_NONFASTFORWARD"))
                    .when(mockGitOperation).pushBranch(any(File.class), eq("main"));
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor?branch=main&commitMessage=msg&baseCommit=" + BASE_COMMIT,
                    HttpMethod.PUT, descriptorEntity(), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(response.getBody()).contains("rejected");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenInitDescriptorAndRemoteRejectsPushThenAssertConflict() throws IOException {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Rejected Init Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWrite();
            doThrow(new GitOperationException("pushBranch",
                    "Remote rejected update for refs/heads/main: REJECTED_NONFASTFORWARD"))
                    .when(mockGitOperation).pushBranch(any(File.class), eq("main"));
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor",
                    HttpMethod.POST, descriptorEntity(), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenInitDescriptorWithUnchangedContentThenAssertNoOpSuccess() throws IOException {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Unchanged Init Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForWriteWithNoChanges();
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/descriptor",
                    HttpMethod.POST, descriptorEntity(), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
            verify(mockGitOperation, never()).commit(any(File.class), any(Commit.class));
            verify(mockGitOperation, never()).pushBranch(any(File.class), anyString());
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    // ==================== Tag edge cases ====================

    @Test
    void whenCreateTagWithCommitHashThenCloneAtCommitAndPushOnlyTheTag() throws Exception {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Commit Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForTagCreation("abc123def4567890abc123def4567890abc123de");
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            TagRes tagRequest = new TagRes();
            tagRequest.setName("v2.0.0");
            tagRequest.setCommitHash("abc123d");

            ResponseEntity<TagRes> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags",
                    HttpMethod.POST, new HttpEntity<>(tagRequest, authHeaders()), TagRes.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody().getCommitHash()).isEqualTo("abc123def4567890abc123def4567890abc123de");
            ArgumentCaptor<RepositoryPointer> pointerCaptor = ArgumentCaptor.forClass(RepositoryPointer.class);
            verify(mockGitOperation).readRepository(any(Repository.class), pointerCaptor.capture(), any(Consumer.class));
            assertThat(pointerCaptor.getValue()).isInstanceOf(RepositoryPointerCommit.class);
            assertThat(pointerCaptor.getValue().getRefValue()).isEqualTo("abc123d");
            verify(mockGitOperation).pushTag(any(File.class), eq("v2.0.0"));
            verify(mockGitOperation, never()).push(any(File.class), anyBoolean());
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateTagWithoutCommitHashThenResponseCarriesBranchHeadCommit() throws Exception {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Head Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForTagCreation("head-commit-sha");
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            TagRes tagRequest = new TagRes();
            tagRequest.setName("v2.1.0");

            ResponseEntity<TagRes> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags",
                    HttpMethod.POST, new HttpEntity<>(tagRequest, authHeaders()), TagRes.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            assertThat(response.getBody().getCommitHash()).isEqualTo("head-commit-sha");
            ArgumentCaptor<RepositoryPointer> pointerCaptor = ArgumentCaptor.forClass(RepositoryPointer.class);
            verify(mockGitOperation).readRepository(any(Repository.class), pointerCaptor.capture(), any(Consumer.class));
            assertThat(pointerCaptor.getValue()).isInstanceOf(RepositoryPointerBranch.class);
            assertThat(pointerCaptor.getValue().getRefValue()).isEqualTo("main");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    @Test
    void whenCreateTagAndRemoteRejectsTagThenReturnConflict() throws Exception {
        DataProductRes testDataProduct = createAndSaveTestDataProduct("Tag Rejected Product", "test-repo-id", "test-owner-id", DataProductRepoProviderType.GITHUB);
        String testUuid = testDataProduct.getUuid();

        try {
            setupMockGitOperationForTagCreation("head-commit-sha");
            doThrow(new GitOperationException("pushTag",
                    "Remote rejected update for refs/tags/v1.0.0: REJECTED_ALREADY_EXISTS"))
                    .when(mockGitOperation).pushTag(any(File.class), eq("v1.0.0"));
            when(mockGitProvider.getRepository("test-repo-id", "test-owner-id")).thenReturn(Optional.of(buildMockRepository()));

            TagRes tagRequest = new TagRes();
            tagRequest.setName("v1.0.0");

            ResponseEntity<String> response = rest.exchange(
                    apiUrl(RoutesV2.DATA_PRODUCTS) + "/" + testUuid + "/repository/tags",
                    HttpMethod.POST, new HttpEntity<>(tagRequest, authHeaders()), String.class);

            assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
            assertThat(response.getBody()).contains("rejected");
        } finally {
            rest.delete(apiUrl(RoutesV2.DATA_PRODUCTS, "/" + testUuid));
        }
    }

    private void assertPutDescriptorBadRequest(String url, HttpEntity<String> entity, String expectedParameter) {
        ResponseEntity<String> response = rest.exchange(url, HttpMethod.PUT, entity, String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).contains("Missing required parameter: " + expectedParameter);
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.set("x-odm-gpauth-type", "PAT");
        headers.set("x-odm-gpauth-param-token", "test-token");
        return headers;
    }

    private HttpEntity<String> descriptorEntity() {
        HttpHeaders headers = authHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>("""
                {
                    "dataProductDescriptor": "1.0.0",
                    "info": {
                        "name": "Test Data Product",
                        "version": "1.0.0"
                    }
                }
                """, headers);
    }

    private Repository buildMockRepository() {
        Repository mockRepository = new Repository();
        mockRepository.setId("test-repo-id");
        mockRepository.setName("test-repo");
        mockRepository.setCloneUrlHttp("https://github.com/test-owner/test-repo.git");
        mockRepository.setCloneUrlSsh("git@github.com:test-owner/test-repo.git");
        mockRepository.setDefaultBranch("main");
        mockRepository.setOwnerId("test-owner-id");
        return mockRepository;
    }

    // ==================== Helper Methods for Tag Creation ====================

    private DataProductRes createAndSaveTestDataProductWithAdditionalRepo(
            String name,
            String rootExternalId,
            String additionalExternalId,
            String additionalRepositoryKey,
            String ownerId
    ) {
        DataProductRes dataProductRes = createAndSaveTestDataProduct(name, rootExternalId, ownerId, DataProductRepoProviderType.GITHUB);

        DataProductAdditionalRepoRes additionalRepo = new DataProductAdditionalRepoRes();
        additionalRepo.setRepositoryKey(additionalRepositoryKey);
        additionalRepo.setName(additionalRepositoryKey);
        additionalRepo.setExternalIdentifier(additionalExternalId);
        additionalRepo.setRemoteUrlHttp("https://github.com/" + additionalExternalId + ".git");
        additionalRepo.setRemoteUrlSsh("git@github.com:" + additionalExternalId + ".git");
        additionalRepo.setDefaultBranch("main");
        additionalRepo.setProviderType(DataProductRepoProviderTypeRes.GITHUB);
        additionalRepo.setProviderBaseUrl("https://github.com");
        additionalRepo.setOwnerId(ownerId);
        additionalRepo.setOwnerType(DataProductRepoOwnerTypeRes.ORGANIZATION);

        dataProductRes.setAdditionalDataProductRepos(Collections.singletonList(additionalRepo));

        ResponseEntity<DataProductRes> updateResponse = rest.exchange(
                apiUrl(RoutesV2.DATA_PRODUCTS, "/" + dataProductRes.getUuid()),
                HttpMethod.PUT,
                new HttpEntity<>(dataProductRes),
                DataProductRes.class
        );
        assertThat(updateResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        return updateResponse.getBody();
    }

    /**
     * Sets up mock GitOperation for tag creation with a specific commit SHA
     */
    private void setupMockGitOperationForTagCreation(String commitSha) throws Exception {
        // Create a temporary directory to simulate repository content
        File mockRepoDir = Files.createTempDirectory("mock-repo-tag-").toFile();
        mockRepoDir.deleteOnExit();

        // Mock getRepositoryContent to return the temporary directory
        doAnswer(invocation -> {
            invocation.getArgument(2, Consumer.class).accept(mockRepoDir);
            return null;
        }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));

        // Mock getLatestCommitSha to return the provided commit SHA (for default branch case)
        when(mockGitOperation.getHeadSha(any(File.class), anyString()))
                .thenReturn(commitSha);
        // Commit pointer case: the clone is checked out at the requested commit
        when(mockGitOperation.getCheckedOutCommitSha(any(File.class)))
                .thenReturn(commitSha);

        // Mock addTag to do nothing (tag creation)
        doNothing().when(mockGitOperation).addTag(any(File.class), any(Tag.class));
    }

    /**
     * Sets up mock GitOperation for tag creation with a branch name
     */
    private void setupMockGitOperationForTagCreationWithBranch(String branchName, String commitSha) throws Exception {
        // Create a temporary directory to simulate repository content
        File mockRepoDir = Files.createTempDirectory("mock-repo-tag-branch-").toFile();
        mockRepoDir.deleteOnExit();

        // Mock getRepositoryContent to return the temporary directory
        doAnswer(invocation -> {
            invocation.getArgument(2, Consumer.class).accept(mockRepoDir);
            return null;
        }).when(mockGitOperation).readRepository(any(Repository.class), any(RepositoryPointer.class), any(Consumer.class));

        // Mock getLatestCommitSha to return the provided commit SHA for the specific branch
        when(mockGitOperation.getHeadSha(any(File.class), eq(branchName)))
                .thenReturn(commitSha);

        // Mock addTag to do nothing (tag creation)
        doNothing().when(mockGitOperation).addTag(any(File.class), any(Tag.class));
    }

}