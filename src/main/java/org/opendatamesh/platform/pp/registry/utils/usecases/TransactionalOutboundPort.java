package org.opendatamesh.platform.pp.registry.utils.usecases;

import java.util.function.Function;

public interface TransactionalOutboundPort {

    void doInTransaction(Runnable runnable);

    <T, R> R doInTransactionWithResults(Function<T, R> function, T arg);

    /**
     * Runs the given action only after the current transaction has been committed
     * (e.g. to emit a notification about changes that other services must be able to read).
     * If the transaction rolls back, the action is never run.
     * When no transaction is active, the action is run immediately.
     */
    void doAfterCommit(Runnable runnable);
}
