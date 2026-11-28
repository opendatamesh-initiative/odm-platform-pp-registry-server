package org.opendatamesh.platform.pp.registry.utils.repositories;

import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.util.function.Supplier;

/**
 * Maps a violation of a database unique constraint (e.g. one of the natural-key unique indexes) to a
 * {@link ResourceConflictException}, so that a concurrent duplicate that slips through the service-level
 * natural-key checks is reported as 409 Conflict instead of a generic error.
 */
public final class UniqueConstraintViolations {

    /**
     * SQLSTATE "unique_violation" (SQL standard, used by both PostgreSQL and H2).
     */
    private static final String UNIQUE_VIOLATION_SQL_STATE = "23505";

    private UniqueConstraintViolations() {
    }

    public static <T> T translate(Supplier<T> action) {
        try {
            return action.get();
        } catch (DataIntegrityViolationException e) {
            if (isUniqueViolation(e)) {
                throw new ResourceConflictException("The resource conflicts with an already existing one", e);
            }
            throw e;
        }
    }

    static boolean isUniqueViolation(Throwable throwable) {
        for (Throwable cause = throwable; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException
                    && UNIQUE_VIOLATION_SQL_STATE.equals(sqlException.getSQLState())) {
                return true;
            }
        }
        return false;
    }
}
