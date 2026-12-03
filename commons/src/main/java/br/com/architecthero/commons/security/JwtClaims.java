package br.com.architecthero.commons.security;

/**
 * Nomes padronizados das claims JWT emitidas pelo auth-service e validadas pelos demais serviços.
 */
public final class JwtClaims {

    public static final String USER_ID = "uid";
    public static final String NAME = "name";
    public static final String EMAIL = "email";
    public static final String ROLE = "role";
    public static final String TOKEN_TYPE = "token_type";

    public static final String ACCESS_TOKEN = "ACCESS";
    public static final String REFRESH_TOKEN = "REFRESH";

    private JwtClaims() {
    }
}
