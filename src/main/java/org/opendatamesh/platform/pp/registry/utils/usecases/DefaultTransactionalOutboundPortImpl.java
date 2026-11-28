package org.opendatamesh.platform.pp.registry.utils.usecases;

import org.opendatamesh.platform.pp.registry.utils.repositories.UniqueConstraintViolations;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Function;

@Component
public class DefaultTransactionalOutboundPortImpl implements TransactionalOutboundPort {

    private final TransactionTemplate transactionTemplate;

    public DefaultTransactionalOutboundPortImpl(PlatformTransactionManager transactionManager) {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.transactionTemplate.setIsolationLevel(TransactionDefinition.ISOLATION_SERIALIZABLE);
    }

    @Override
    public void doInTransaction(Runnable runnable) {
        UniqueConstraintViolations.translate(() -> {
            transactionTemplate.executeWithoutResult(status -> runnable.run());
            return null;
        });
    }

    @Override
    public <T, R> R doInTransactionWithResults(Function<T, R> function, T arg) {
        return UniqueConstraintViolations.translate(() -> transactionTemplate.execute(status -> function.apply(arg)));
    }

    @Override
    public void doAfterCommit(Runnable runnable) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            runnable.run();
            return;
        }
        // If the use case runs inside an outer transaction, this fires when the outermost transaction commits.
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                runnable.run();
            }
        });
    }
}
