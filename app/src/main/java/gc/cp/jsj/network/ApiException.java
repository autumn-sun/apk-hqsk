package gc.cp.jsj.network;

public final class ApiException extends Exception {
    public enum Kind { TRANSPORT, HTTP, BUSINESS, PROTOCOL }
    public final Kind kind;
    public final String code;

    public ApiException(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
    }

    public ApiException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.code = "";
    }
}
