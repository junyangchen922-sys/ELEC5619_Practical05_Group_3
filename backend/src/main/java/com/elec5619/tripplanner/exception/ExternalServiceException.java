package com.elec5619.tripplanner.exception;

/**
 * Raised when a third-party service cannot be reached, times out, or returns
 * an unusable response.
 *
 * INFRA-6: all external integrations throw this rather than leaking
 * client-specific exceptions into the service layer, so that callers have one
 * type to catch when deciding how to degrade.
 */
public class ExternalServiceException extends RuntimeException {

    private final String serviceName;

    public ExternalServiceException(String serviceName, String message, Throwable cause) {
        super(message, cause);
        this.serviceName = serviceName;
    }

    public String getServiceName() {
        return serviceName;
    }
}
