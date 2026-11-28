package org.opendatamesh.platform.pp.registry.dataproduct.services.usecases.updatefields;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductAdditionalRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepoProviderType;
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
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(null, "Display", "Desc", null, null);
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UUID is required for data product fields update");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenUuidIsEmptyThenThrowBadRequestException() {
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand("", "Display", "Desc", null, null);
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UUID is required for data product fields update");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenUuidIsBlankThenThrowBadRequestException() {
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand("   ", "Display", "Desc", null, null);
        DataProductDocumentationFieldsUpdater updater = new DataProductDocumentationFieldsUpdater(command, presenter, persistencePort, transactionalPort);

        assertThatThrownBy(updater::execute)
                .isInstanceOf(BadRequestException.class)
                .hasMessage("UUID is required for data product fields update");

        verifyNoInteractions(persistencePort, presenter, transactionalPort);
    }

    @Test
    void whenNoExistingDataProductThenThrowNotFoundException() {
        String wrongUuid = "test-uuid-error";
        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(wrongUuid, "Display", "Desc", null, null);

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
                null,
                null);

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
                "test-uuid-123", "Updated", "Updated", null, null);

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
                existingDataProduct.getUuid(), null, null, null, List.of(incoming));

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
                existingDataProduct.getUuid(), "Updated Display", null, null, null);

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
                existingDataProduct.getUuid(), null, null, null, List.of());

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
                existingDataProduct.getUuid(), null, null, null, List.of(additionalRepo("data-repo")));

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        assertThat(capturedSavedDataProduct().getAdditionalDataProductRepos())
                .extracting(DataProductAdditionalRepo::getRepositoryKey)
                .containsExactly("data-repo");
    }

    @Test
    void whenDataProductRepoOmittedThenExistingRepoIsLeftUnchanged() {
        DataProduct existingDataProduct = existingDataProduct();
        DataProductRepo existingRepo = dataProductRepo("existing-repo-uuid", "existing-repo");
        existingRepo.setDataProduct(existingDataProduct);
        existingDataProduct.setDataProductRepo(existingRepo);

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), "Updated Display", null, null, null);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getDataProductRepo()).isSameAs(existingRepo);
        assertThat(saved.getDataProductRepo().getName()).isEqualTo("existing-repo");
    }

    @Test
    void whenDataProductRepoProvidedAndRepoExistsThenFieldsAreCopiedOntoExistingRepo() {
        DataProduct existingDataProduct = existingDataProduct();
        DataProductRepo existingRepo = dataProductRepo("existing-repo-uuid", "existing-repo");
        existingRepo.setDataProduct(existingDataProduct);
        existingDataProduct.setDataProductRepo(existingRepo);

        // Same uuid as returned by a GET: must not be attached as a detached entity
        DataProductRepo incoming = dataProductRepo("existing-repo-uuid", "renamed-repo");
        incoming.setDefaultBranch("develop");
        incoming.setProviderType(DataProductRepoProviderType.GITLAB);

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, incoming, null);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getDataProductRepo()).isSameAs(existingRepo);
        assertThat(saved.getDataProductRepo().getUuid()).isEqualTo("existing-repo-uuid");
        assertThat(saved.getDataProductRepo().getName()).isEqualTo("renamed-repo");
        assertThat(saved.getDataProductRepo().getDefaultBranch()).isEqualTo("develop");
        assertThat(saved.getDataProductRepo().getProviderType()).isEqualTo(DataProductRepoProviderType.GITLAB);
        assertThat(saved.getDataProductRepo().getDataProduct()).isSameAs(existingDataProduct);
    }

    @Test
    void whenDataProductRepoProvidedAndNoRepoExistsThenNewRepoIsAttached() {
        DataProduct existingDataProduct = existingDataProduct();

        DataProductRepo incoming = dataProductRepo("client-provided-uuid", "new-repo");

        DataProductDocumentationFieldsUpdateCommand command = new DataProductDocumentationFieldsUpdateCommand(
                existingDataProduct.getUuid(), null, null, incoming, null);

        stubSuccessfulSave(existingDataProduct);

        newUpdater(command).execute();

        DataProduct saved = capturedSavedDataProduct();
        assertThat(saved.getDataProductRepo()).isSameAs(incoming);
        assertThat(saved.getDataProductRepo().getUuid()).isNull();
        assertThat(saved.getDataProductRepo().getDataProduct()).isSameAs(existingDataProduct);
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

    private DataProductRepo dataProductRepo(String uuid, String name) {
        DataProductRepo dataProductRepo = new DataProductRepo();
        dataProductRepo.setUuid(uuid);
        dataProductRepo.setName(name);
        dataProductRepo.setDefaultBranch("main");
        dataProductRepo.setProviderType(DataProductRepoProviderType.GITHUB);
        return dataProductRepo;
    }

    private DataProductAdditionalRepo additionalRepo(String repositoryKey) {
        DataProductAdditionalRepo additionalRepo = new DataProductAdditionalRepo();
        additionalRepo.setRepositoryKey(repositoryKey);
        additionalRepo.setName(repositoryKey);
        return additionalRepo;
    }
}
