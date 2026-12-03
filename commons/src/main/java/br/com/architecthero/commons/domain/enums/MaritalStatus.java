package br.com.architecthero.commons.domain.enums;

/**
 * Estado civil utilizado no cadastro de usuários (Auth Service).
 */
public enum MaritalStatus {
    SOLTEIRO("Solteiro(a)"),
    CASADO("Casado(a)"),
    DIVORCIADO("Divorciado(a)"),
    VIUVO("Viúvo(a)"),
    UNIAO_ESTAVEL("União Estável");

    private final String description;

    MaritalStatus(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
