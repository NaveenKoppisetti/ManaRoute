package com.manaroute.common.api;

import java.sql.SQLException;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.PessimisticLockException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.CannotCreateTransactionException;

public enum DatabaseFailure {

    TEMPORARILY_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    RETRYABLE_TRANSACTION(HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    DatabaseFailure(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }

    public static DatabaseFailure classify(Throwable failure) {
        var result = INTERNAL_ERROR;
        for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
            if (cause instanceof PessimisticLockingFailureException || cause instanceof LockTimeoutException
                    || cause instanceof PessimisticLockException) {
                return RETRYABLE_TRANSACTION;
            }
            if (cause instanceof CannotCreateTransactionException || cause instanceof DataAccessResourceFailureException
                    || cause instanceof TransientDataAccessResourceException) {
                result = TEMPORARILY_UNAVAILABLE;
            }
            if (cause instanceof SQLException sql && sql.getSQLState() != null) {
                switch (sql.getSQLState()) {
                    case "40001", "40P01", "55P03" -> {
                        return RETRYABLE_TRANSACTION;
                    }
                    case "53300", "57P01", "57P02", "57P03" -> result = TEMPORARILY_UNAVAILABLE;
                    default -> {
                        if (sql.getSQLState().startsWith("08")) {
                            result = TEMPORARILY_UNAVAILABLE;
                        }
                    }
                }
            }
        }
        return result;
    }
}
