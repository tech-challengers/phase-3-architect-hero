package br.com.architecthero.commons.security;

/**
 * Constantes de RBAC Roles para uso em anotações de segurança (ex.: @PreAuthorize)
 * no auth-service e no scheduling-service.
 */
public final class RoleConstants {

    public static final String MEDICO = "MEDICO";
    public static final String ENFERMEIRA = "ENFERMEIRA";
    public static final String PACIENTE = "PACIENTE";

    public static final String ROLE_MEDICO = "ROLE_MEDICO";
    public static final String ROLE_ENFERMEIRA = "ROLE_ENFERMEIRA";
    public static final String ROLE_PACIENTE = "ROLE_PACIENTE";

    private RoleConstants() {
    }
}
