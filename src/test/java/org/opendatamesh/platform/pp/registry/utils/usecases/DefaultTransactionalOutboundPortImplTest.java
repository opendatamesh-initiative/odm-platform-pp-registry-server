package org.opendatamesh.platform.pp.registry.utils.usecases;

import org.junit.jupiter.api.Test;
import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DefaultTransactionalOutboundPortImplTest {

    private final RecordingTransactionManager transactionManager = new RecordingTransactionManager();
    private final DefaultTransactionalOutboundPortImpl transactionalPort = new DefaultTransactionalOutboundPortImpl(transactionManager);

    @Test
    void whenTransactionCommitsThenAfterCommitActionRunsAfterTheCommit() {
        List<String> events = transactionManager.events;

        transactionalPort.doInTransaction(() -> {
            transactionalPort.doAfterCommit(() -> events.add("after-commit action"));
            events.add("transaction body");
        });

        assertThat(events).containsExactly("transaction body", "commit", "after-commit action");
    }

    @Test
    void whenTransactionRollsBackThenAfterCommitActionDoesNotRun() {
        List<String> events = transactionManager.events;

        assertThatThrownBy(() -> transactionalPort.doInTransaction(() -> {
            transactionalPort.doAfterCommit(() -> events.add("after-commit action"));
            throw new IllegalStateException("failure");
        })).isInstanceOf(IllegalStateException.class);

        assertThat(events).containsExactly("rollback");
    }

    @Test
    void whenNoTransactionIsActiveThenAfterCommitActionRunsImmediately() {
        List<String> events = new ArrayList<>();

        transactionalPort.doAfterCommit(() -> events.add("action"));

        assertThat(events).containsExactly("action");
    }

    @Test
    void whenUniqueConstraintIsViolatedThenResourceConflictExceptionIsThrown() {
        DataIntegrityViolationException uniqueViolation = new DataIntegrityViolationException(
                "duplicate", new SQLException("duplicate key value violates unique constraint", "23505"));

        assertThatThrownBy(() -> transactionalPort.doInTransaction(() -> {
            throw uniqueViolation;
        })).isInstanceOf(ResourceConflictException.class).hasCause(uniqueViolation);
    }

    @Test
    void whenOtherIntegrityConstraintIsViolatedThenTheExceptionIsPropagated() {
        DataIntegrityViolationException notNullViolation = new DataIntegrityViolationException(
                "not null", new SQLException("null value violates not-null constraint", "23502"));

        assertThatThrownBy(() -> transactionalPort.doInTransaction(() -> {
            throw notNullViolation;
        })).isSameAs(notNullViolation);
    }

    /**
     * Minimal transaction manager that records commits and rollbacks, so that the transaction
     * synchronization lifecycle of {@link AbstractPlatformTransactionManager} can be observed.
     */
    private static class RecordingTransactionManager extends AbstractPlatformTransactionManager {
        private final List<String> events = new ArrayList<>();

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            events.add("commit");
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            events.add("rollback");
        }
    }
}
