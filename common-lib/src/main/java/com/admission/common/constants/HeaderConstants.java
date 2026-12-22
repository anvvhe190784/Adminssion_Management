package com.admission.common.constants;

public final class HeaderConstants {

    public static final String CORRELATION_ID = "X-Correlation-Id";
    public static final String USER_ID = "X-User-Id";
    public static final String USER_EMAIL = "X-User-Email";
    public static final String USER_ROLES = "X-User-Roles";
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String MDC_CORRELATION_ID = "correlationId";

    public static final String CLAIM_TOKEN_TYPE = "type";
    public static final String CLAIM_EMAIL = "email";
    public static final String CLAIM_ROLES = "roles";
    public static final String TOKEN_TYPE_ACCESS = "ACCESS";
    public static final String TOKEN_TYPE_REFRESH = "REFRESH";
    public static final String REDIS_BLACKLIST_PREFIX = "blacklist:";

    private HeaderConstants() {
    }
}
