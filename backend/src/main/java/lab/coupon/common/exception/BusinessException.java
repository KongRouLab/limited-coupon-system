package lab.coupon.common.exception;

public final class BusinessException extends RuntimeException {
    public enum Reason { INVALID_INPUT, UNAUTHENTICATED, FORBIDDEN, NOT_FOUND, CONFLICT, UNAVAILABLE, CATALOG_CHANGED }

    private final Reason reason;

    public BusinessException(Reason reason) {
        this(reason, null);
    }

    public BusinessException(Reason reason, String message) {
        this(reason, message, null);
    }

    public BusinessException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
