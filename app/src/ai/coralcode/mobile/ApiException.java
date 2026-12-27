package ai.coralcode.mobile;

/** HTTP failure with the upstream status/code kept for auth vs transient handling. */
public class ApiException extends Exception {
    public final int status;
    public final String code;

    public ApiException(String message, int status, String code) {
        super(message);
        this.status = status;
        this.code = code == null ? "" : code;
    }

    public ApiException(String message, int status, String code, Throwable cause) {
        super(message, cause);
        this.status = status;
        this.code = code == null ? "" : code;
    }
}
