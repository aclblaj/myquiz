package com.unitbv.myquiz.iam.exception;

import org.hibernate.exception.ConstraintViolationException;

import java.sql.SQLException;
import java.util.Set;

/**
 * Detects only the explicitly named IAM uniqueness constraints that are safe to
 * expose as a conflict. All other database integrity failures remain internal
 * errors.
 */
final class KnownConstraintConflictDetector {
    private static final Set<String> KNOWN_UNIQUE_CONSTRAINTS = Set.of(
            "roles_name_key",
            "permissions_name_key"
    );

    private KnownConstraintConflictDetector() {
    }

    static boolean isKnownUniqueConflict(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof ConstraintViolationException violation
                    && KNOWN_UNIQUE_CONSTRAINTS.contains(violation.getConstraintName())) {
                return true;
            }
            if (current instanceof SQLException sqlException
                    && "23505".equals(sqlException.getSQLState())
                    && containsKnownConstraint(sqlException.getMessage())) {
                return true;
            }
        }
        return false;
    }

    private static boolean containsKnownConstraint(String message) {
        if (message == null) {
            return false;
        }
        return KNOWN_UNIQUE_CONSTRAINTS.stream()
                .anyMatch(constraint -> message.contains("\"" + constraint + "\"")
                        || message.contains(constraint));
    }
}
