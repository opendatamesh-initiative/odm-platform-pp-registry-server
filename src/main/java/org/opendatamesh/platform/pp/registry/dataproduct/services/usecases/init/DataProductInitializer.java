package org.opendatamesh.platform.pp.registry.dataproduct.services.usecases.init;

import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProduct;
import org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductValidationState;
import org.opendatamesh.platform.pp.registry.exceptions.BadRequestException;
import org.opendatamesh.platform.pp.registry.utils.usecases.TransactionalOutboundPort;
import org.opendatamesh.platform.pp.registry.utils.usecases.UseCase;
import org.springframework.util.StringUtils;

import java.util.Optional;

import static org.opendatamesh.platform.pp.registry.dataproduct.entities.DataProductValidationState.PENDING;

class DataProductInitializer implements UseCase {
    private final DataProductInitCommand command;
    private final DataProductInitPresenter presenter;

    private final DataProductInitializerNotificationOutboundPort notificationsPort;
    private final DataProductInitializerPersistenceOutboundPort persistencePort;
    private final TransactionalOutboundPort transactionalPort;

    DataProductInitializer(DataProductInitCommand command,
                           DataProductInitPresenter presenter,
                           DataProductInitializerNotificationOutboundPort notificationsPort,
                           DataProductInitializerPersistenceOutboundPort persistencePort, TransactionalOutboundPort transactionalPort) {
        this.command = command;
        this.presenter = presenter;
        this.notificationsPort = notificationsPort;
        this.persistencePort = persistencePort;
        this.transactionalPort = transactionalPort;
    }

    @Override
    public void execute() {
        validateCommand(command);

        transactionalPort.doInTransaction(() -> {
            DataProduct dataProduct = command.dataProduct();
            handleExistentDataProduct(dataProduct);

            dataProduct.setValidationState(PENDING);
            DataProduct initializedDataProduct = persistencePort.save(dataProduct);

            transactionalPort.doAfterCommit(() -> notificationsPort.emitDataProductInitializationRequested(initializedDataProduct));
            presenter.presentDataProductInitialized(initializedDataProduct);
        });
    }

    private void handleExistentDataProduct(DataProduct dataProduct) {
        Optional<DataProduct> existentDataProduct = persistencePort.findByFqn(dataProduct.getFqn());

        if (existentDataProduct.isPresent()) {
            DataProductValidationState existentValidationState = existentDataProduct.get().getValidationState();
            if (existentValidationState == null) {
                // e.g. a data product created through the CRUD API without a validation state
                throw new BadRequestException("Impossible to init a data product already existent and without a validation state.");
            }
            switch (existentValidationState) {
                case PENDING ->
                        throw new BadRequestException("Impossible to init a data product already existent and in PENDING validation state.");
                case APPROVED ->
                        throw new BadRequestException("Impossible to init a data product already existent and APPROVED.");
                case REJECTED -> persistencePort.delete(existentDataProduct.get());
                default ->
                        throw new IllegalStateException(String.format("DataProductInitializer use case, unexpected data product validation state: %s", existentValidationState));
            }
        }
    }

    private void validateCommand(DataProductInitCommand command) {
        if (command == null) {
            throw new BadRequestException("DataProductInitCommand cannot be null");
        }

        if (command.dataProduct() == null) {
            throw new BadRequestException("DataProduct cannot be null");
        }

        DataProduct dataProduct = command.dataProduct();

        // Validate FQN is present - required for finding existing data products in persistence port
        if (!StringUtils.hasText(dataProduct.getFqn())) {
            throw new BadRequestException("FQN is required for data product initialization");
        }
    }
}
