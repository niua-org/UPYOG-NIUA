package com.example.gateway.exception;

/**
 * Thrown when RBAC runs but {@code RequestInfo.userInfo} is absent.
 * Mapped by {@link com.example.gateway.utils.ExceptionUtils} to the same eGov error JSON as a plain
 * {@link RuntimeException} for backward-compatible clients.
 */
public class RbacUserMissingException extends RuntimeException {

    public RbacUserMissingException(String message) {
        super(message);
    }
}