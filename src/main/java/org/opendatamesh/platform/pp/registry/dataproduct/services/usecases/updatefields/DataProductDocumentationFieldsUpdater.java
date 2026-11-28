package org.opendatamesh.platform.pp.registry.dataproduct.services.usecases.updatefields;

import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductAdditionalRepo;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductRepo;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.utils.usecases.TransactionalOutboundPort;
import org.opendatamesh.platform.pp.registry.utils.usecases.UseCase;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

class DataProductDocumentationFieldsUpdater implements UseCase {

    private final DataProductDocumentationFieldsUpdateCommand command;
    private final DataProductFieldsUpdatePresenter presenter;
    private final DataProductDocumentationFieldsUpdaterPersistenceOutboundPort persistencePort;
    private final TransactionalOutboundPort transactionalPort;

    DataProductDocumentationFieldsUpdater(DataProductDocumentationFieldsUpdateCommand command,
                                          DataProductFieldsUpdatePresenter presenter,
                                          DataProductDocumentationFieldsUpdaterPersistenceOutboundPort persistencePort,
                                          TransactionalOutboundPort transactionalPort) {
        this.command = command;
        this.presenter = presenter;
        this.persistencePort = persistencePort;
        this.transactionalPort = transactionalPort;
    }

    @Override
    public void execute() {
        validateCommand(command);

        transactionalPort.doInTransaction(() -> {
            DataProduct dataProduct = persistencePort.findByUuid(command.getUuid());

            if (StringUtils.hasText(command.displayName())) {
                dataProduct.setDisplayName(command.displayName());
            }
            if (command.description() != null) {
                dataProduct.setDescription(command.description());
            }
            // Replace the repository fields only when present; omit leaves the existing repository unchanged.
            if (command.dataProductRepo() != null) {
                replaceDataProductRepo(dataProduct, command.dataProductRepo());
            }

            // Replace additional repos only when the list is present; omit leaves existing extras unchanged.
            if (command.additionalDataProductRepos() != null) {
                replaceAdditionalDataProductRepos(dataProduct, command.additionalDataProductRepos());
            }

            dataProduct = persistencePort.save(dataProduct);
            presenter.presentDataProductFieldsUpdated(dataProduct);
        });
    }

    private void replaceDataProductRepo(DataProduct dataProduct, DataProductRepo newRepo) {
        DataProductRepo persistedRepo = dataProduct.getDataProductRepo();
        if (persistedRepo == null) {
            // The identifier coming from the client is ignored: a new repository row is created.
            newRepo.setUuid(null);
            newRepo.setDataProduct(dataProduct);
            dataProduct.setDataProductRepo(newRepo);
            return;
        }
        // Copy the fields onto the managed entity instead of attaching the (detached) incoming one.
        persistedRepo.setExternalIdentifier(newRepo.getExternalIdentifier());
        persistedRepo.setName(newRepo.getName());
        persistedRepo.setDescription(newRepo.getDescription());
        persistedRepo.setDescriptorRootPath(newRepo.getDescriptorRootPath());
        persistedRepo.setRemoteUrlHttp(newRepo.getRemoteUrlHttp());
        persistedRepo.setRemoteUrlSsh(newRepo.getRemoteUrlSsh());
        persistedRepo.setDefaultBranch(newRepo.getDefaultBranch());
        persistedRepo.setProviderType(newRepo.getProviderType());
        persistedRepo.setProviderBaseUrl(newRepo.getProviderBaseUrl());
        persistedRepo.setOwnerId(newRepo.getOwnerId());
        persistedRepo.setOwnerType(newRepo.getOwnerType());
    }

    private void replaceAdditionalDataProductRepos(DataProduct dataProduct, List<DataProductAdditionalRepo> additionalRepos) {
        List<DataProductAdditionalRepo> persistedRepos = dataProduct.getAdditionalDataProductRepos();
        if (persistedRepos == null) {
            persistedRepos = new ArrayList<>();
            dataProduct.setAdditionalDataProductRepos(persistedRepos);
        } else {
            persistedRepos.clear();
        }
        for (DataProductAdditionalRepo additionalRepo : additionalRepos) {
            additionalRepo.setUuid(null);
            additionalRepo.setDataProduct(dataProduct);
            persistedRepos.add(additionalRepo);
        }
    }

    private void validateCommand(DataProductDocumentationFieldsUpdateCommand command) {
        if (command == null) {
            throw new BadRequestException("DataProductFieldsUpdateCommand cannot be null");
        }
        if (!StringUtils.hasText(command.getUuid())) {
            throw new BadRequestException("UUID is required for data product fields update");
        }
    }
}
