package de.tum.cit.aet.lanyard.platform;

/** A failure with an HTTP status and a stable error code, which the API returns as a problem detail. */
public final class DomainProblem extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;

    private final String code;

    public DomainProblem(int status, String code) {
        this(status, code, null);
    }

    public DomainProblem(int status, String code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public int status() {
        return status;
    }

    public String code() {
        return code;
    }

    public static DomainProblem notFound() {
        return new DomainProblem(404, "not_found");
    }

    public static DomainProblem forbidden() {
        return new DomainProblem(403, "forbidden");
    }

    public static DomainProblem conflict(String code) {
        return new DomainProblem(409, code);
    }

    public static DomainProblem invalid(String code) {
        return new DomainProblem(422, code);
    }
}
