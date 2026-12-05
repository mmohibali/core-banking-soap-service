package dev.mmohibali.corebanking.exception;

public class CoreBankingException extends RuntimeException {

    private final String errorCode;
    private final String correlationId;

    public CoreBankingException(String errorCode, String message, String correlationId) {
        super(message);
        this.errorCode = errorCode;
        this.correlationId = correlationId;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public String getCorrelationId() {
        return correlationId;
    }
}