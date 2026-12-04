package org.opendatamesh.platform.pp.registry.dataproduct.services.usecases.updatefields;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductAdditionalRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.exceptions.NotFoundException;
import org.opendatamesh.platform.pp.registry.utils.usecases.TransactionalOutboundPort;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DataProductDocumentationFieldsUpdaterTest {

    @Mock
    private DataProductFieldsUpdatePresenter presenter;

    @Mock
    private DataProductDocumentationFieldsUpdaterPersistenceOutboundPort persistencePort;

    @Mock
    private TransactionalOutboundPort transactionalPort;

    @Test
    void whenCommandIsNullThenThrowBadRequestException() {
        DataProductDocumentationFieldsUpdateCommand command = null;
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("DataProductFieldsUpdateCommand cannot be null");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenUuidIsNullThenThrowBadRequestException() {
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(null, "Display", "Desc", null, false, null, null, false);
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UUID is required for data product fields update");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenUuidIsEmptyThenThrowBadRequestException() {
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand("", "Display", "Desc", null, false, null, null, false);
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UUID is required for data product fields update");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenUuidIsBlankThenThrowBadRequestException() {
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand("   ", "Display", "Desc", null, false, null, null, false);
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UUID is required for data product fields update");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenNoExistingDataProductThenThrowNotFoundException() {
        String wrongUuid = "test-uuid-error";
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(wrongUuid, "Display", "Desc", null, false, null, null, false);

        when(persistencePort.findByUuid(wrongUuid))
                .thenThrow(new NotFoundException("Resource with id=" + wrongUuid + " not found"));

        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(transactionalPort).doInTransaction(any(Runnable.class));

        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Resource with id=" + wrongUuid + " not found");

        verify(transactionalPort).doInTransaction(any(Runnable.class));
        verify(persistencePort).findByUuid(wrongUuid);
        verifyNoInteractions(presenter);
    }

    @Test
    void whenUpdateSuccessfullyThenPresenterReceivesCorrectDataProduct() {
        DataProduct existingDataProduct = new DataProduct();
        existingDataProduct.setUuid("test-uuid-123");
        existingDataProduct.setFqn("domain:name");
        existingDataProduct.setName("name");
        existingDataProduct.setDomain("domain");
        existingDataProduct.setDisplayName("Original Display");
        existingDataProduct.setDescription("Original Description");

        DataProduct updatedDataProduct = new DataProduct();
        updatedDataProduct.setUuid("test-uuid-123");
        updatedDataProduct.setFqn("domain:name");
        updatedDataProduct.setName("name");
        updatedDataProduct.setDomain("domain");
        updatedDataProduct.setDisplayName("Updated Display");
        updatedDataProduct.setDescription("Updated Description");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                "test-uuid-123",
                "Updated Display",
                "Updated Description",
                null, false,
                null, null, false);

        when(persistencePort.findByUuid("test-uuid-123")).thenReturn(existingDataProduct);
        when(persistencePort.save(any(DataProduct.class))).thenReturn(updatedDataProduct);

        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(transactionalPort).doInTransaction(any(Runnable.class));

        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        updater.execute();

        verify(presenter).presentDataProductFieldsUpdated(argThat(dataProduct ->
                dataProduct.getDisplayName().equals("Updated Display") && dataProduct.getDescription().equals("Updated Description")
        ));
    }

    @Test
    void whenExecuteThenAllOperationsHappenInTransaction() {
        DataProduct existingDataProduct = new DataProduct();
        existingDataProduct.setUuid("test-uuid-123");
        existingDataProduct.setFqn("domain:name");
        existingDataProduct.setName("name");
        existingDataProduct.setDomain("domain");
        existingDataProduct.setDisplayName("Original");
        existingDataProduct.setDescription("Original");

        DataProduct savedDataProduct = new DataProduct();
        savedDataProduct.setUuid("test-uuid-123");
        savedDataProduct.setDisplayName("Updated");
        savedDataProduct.setDescription("Updated");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                "test-uuid-123", "Updated", "Updated", null, false, null, null, false);

        when(persistencePort.findByUuid("test-uuid-123")).thenReturn(existingDataProduct);
        when(persistencePort.save(any(DataProduct.class))).thenReturn(savedDataProduct);

        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(transactionalPort).doInTransaction(any(Runnable.class));

        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        updater.execute();

        verify(transactionalPort).doInTransaction(any(Runnable.class));
        verify(persistencePort).findByUuid("test-uuid-123");
        verify(persistencePort).save(any(DataProduct.class));
        verify(presenter).presentDataProductFieldsUpdated(savedDataProduct);
    }

    @Test
    void whenAdditionalReposProvidedThenReplaceCollectionAndSetParent() {
        DataProduct existingDataProduct = existingDataProduct();
        DataProductAdditionalRepo incoming = additionalRepo("infra-repo");
        incoming.setUuid("incoming-uuid");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, false, List.of(incoming), null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getAdditionalDataProductRepos()).hasSize(1);
        DataProductAdditionalRepo persisted = saved.getAdditionalDataProductRepos().get(0);
        assertThat(persisted.getRepositoryKey()).isEqualTo("infra-repo");
        assertThat(persisted.getUuid()).isNull();
        assertThat(persisted.getDataProduct()).isSameAs(existingDataProduct);
    }

    @Test
    void whenAdditionalReposOmittedThenExistingExtrasAreLeftUnchanged() {
        DataProduct existingDataProduct = existingDataProduct();
        existingDataProduct.setAdditionalDataProductRepos(new ArrayList<>(List.of(additionalRepo("infra-repo"))));

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), "Updated Display", null, null, false, null, null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getDisplayName()).isEqualTo("Updated Display");
        assertThat(saved.getAdditionalDataProductRepos())
                .extracting(DataProductAdditionalRepo::getRepositoryKey)
                .containsExactly("infra-repo");
    }

    @Test
    void whenAdditionalReposEmptyThenExistingExtrasAreCleared() {
        DataProduct existingDataProduct = existingDataProduct();
        existingDataProduct.setAdditionalDataProductRepos(new ArrayList<>(List.of(
                additionalRepo("infra-repo"),
                additionalRepo("app-repo")
        )));

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, false, List.of(), null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getAdditionalDataProductRepos()).isEmpty();
    }

    @Test
    void whenAdditionalReposReplacedThenPreviousKeysAreRemoved() {
        DataProduct existingDataProduct = existingDataProduct();
        existingDataProduct.setAdditionalDataProductRepos(new ArrayList<>(List.of(
                additionalRepo("infra-repo"),
                additionalRepo("app-repo")
        )));

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, false, List.of(additionalRepo("data-repo")), null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getAdditionalDataProductRepos())
                .extracting(DataProductAdditionalRepo::getRepositoryKey)
                .containsExactly("data-repo");
    }

    @Test
    void whenDataProductRepoOmittedThenExistingRepoIsKept() {
        DataProduct existingDataProduct = existingDataProduct();
        DataProductRepo existingRepo = dataProductRepo("existing-repo");
        existingDataProduct.setDataProductRepo(existingRepo);

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), "Updated Display", null, null, false, null, null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getDataProductRepo()).isSameAs(existingRepo);
    }

    @Test
    void whenDataProductRepoExplicitlyNullThenExistingRepoIsRemoved() {
        DataProduct existingDataProduct = existingDataProduct();
        existingDataProduct.setDataProductRepo(dataProductRepo("existing-repo"));

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, true, null, null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getDataProductRepo()).isNull();
    }

    @Test
    void whenDataProductRepoProvidedThenRepoIsReplacedAndParentSet() {
        DataProduct existingDataProduct = existingDataProduct();
        existingDataProduct.setDataProductRepo(dataProductRepo("existing-repo"));
        DataProductRepo incomingRepo = dataProductRepo("incoming-repo");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, incomingRepo, true, null, null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getDataProductRepo()).isSameAs(incomingRepo);
        assertThat(incomingRepo.getDataProduct()).isSameAs(existingDataProduct);
    }

    @Test
    void whenBlueprintProvidedThenBlueprintIsSet() {
        DataProduct existingDataProduct = existingDataProduct();
        JsonNode blueprint = blueprint("bp-uuid-1", "bp-one");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, false, null, blueprint, true);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getBlueprint()).isEqualTo(blueprint);
    }

    @Test
    void whenBlueprintOmittedThenExistingBlueprintAndRepoAreKept() {
        DataProduct existingDataProduct = existingDataProduct();
        JsonNode existingBlueprint = blueprint("bp-uuid-1", "bp-one");
        DataProductRepo existingRepo = dataProductRepo("existing-repo");
        existingDataProduct.setBlueprint(existingBlueprint);
        existingDataProduct.setDataProductRepo(existingRepo);

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), "Updated Display", null, null, false, null, null, false);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getBlueprint()).isEqualTo(existingBlueprint);
        assertThat(saved.getDataProductRepo()).isSameAs(existingRepo);
    }

    @Test
    void whenBlueprintExplicitlyNullThenExistingBlueprintIsRemoved() {
        DataProduct existingDataProduct = existingDataProduct();
        existingDataProduct.setBlueprint(blueprint("bp-uuid-1", "bp-one"));

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, false, null, null, true);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getBlueprint()).isNull();
    }

    @Test
    void whenLinkOnlyUpdateThenRepositoriesAreKept() {
        DataProduct existingDataProduct = existingDataProduct();
        DataProductRepo existingRepo = dataProductRepo("existing-repo");
        existingDataProduct.setDataProductRepo(existingRepo);
        existingDataProduct.setAdditionalDataProductRepos(new ArrayList<>(List.of(additionalRepo("infra-repo"))));
        existingDataProduct.setBlueprint(blueprint("bp-uuid-1", "bp-one"));
        JsonNode newBlueprint = blueprint("bp-uuid-2", "bp-two");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, null, false, null, newBlueprint, true);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getBlueprint()).isEqualTo(newBlueprint);
        assertThat(saved.getDataProductRepo()).isSameAs(existingRepo);
        assertThat(saved.getAdditionalDataProductRepos())
                .extracting(DataProductAdditionalRepo::getRepositoryKey)
                .containsExactly("infra-repo");
        assertThat(saved.getDisplayName()).isEqualTo("Original Display");
        assertThat(saved.getDescription()).isEqualTo("Original Description");
    }

    private DataProductDocumentationFieldsUpdater newUpdater(DataProductDocumentationFieldsUpdateCommand command) {
        return new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);
    }

    private void stubSuccessfulSave(DataProduct existingDataProduct) {
        when(persistencePort.findByUuid(existingDataProduct.getUuid())).thenReturn(existingDataProduct);
        when(persistencePort.save(any(DataProduct.class))).thenAnswer(invocation -> invocation.getArgument(0));
        doAnswer(invocation -> {
            Runnable runnable = invocation.getArgument(0);
            runnable.run();
            return null;
        }).when(transactionalPort).doInTransaction(any(Runnable.class));
    }

    private DataProduct capturedSavedDataProduct() {
        ArgumentCaptor<DataProduct> captor = ArgumentCaptor.forClass(DataProduct.class);
        verify(persistencePort).save(captor.capture());
        return captor.getValue();
    }

    private DataProduct existingDataProduct() {
        DataProduct existingDataProduct = new DataProduct();
        existingDataProduct.setUuid("test-uuid-123");
        existingDataProduct.setFqn("domain:name");
        existingDataProduct.setName("name");
        existingDataProduct.setDomain("domain");
        existingDataProduct.setDisplayName("Original Display");
        existingDataProduct.setDescription("Original Description");
        return existingDataProduct;
    }

    private DataProductAdditionalRepo additionalRepo(String repositoryKey) {
        DataProductAdditionalRepo additionalRepo = new DataProductAdditionalRepo();
        additionalRepo.setRepositoryKey(repositoryKey);
        additionalRepo.setName(repositoryKey);
        return additionalRepo;
    }

    private DataProductRepo dataProductRepo(String name) {
        DataProductRepo dataProductRepo = new DataProductRepo();
        dataProductRepo.setName(name);
        return dataProductRepo;
    }

    private JsonNode blueprint(String blueprintUuid, String blueprintName) {
        ObjectNode blueprint = JsonNodeFactory.instance.objectNode();
        blueprint.put("schemaVersion", "1");
        blueprint.put("blueprintUuid", blueprintUuid);
        blueprint.put("blueprintName", blueprintName);
        return blueprint;
    }
}
