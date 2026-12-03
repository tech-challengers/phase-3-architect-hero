package br.com.architecthero.commons.domain.enums;

/**
 * Especialidades médicas disponíveis para consulta (Agendamento, Notificação e Histórico).
 */
public enum Specialty {
    OTORRINO("Otorrinolaringologia"),
    DERMATOLOGISTA("Dermatologia"),
    CLINICO_GERAL("Clínica Geral"),
    CARDIOLOGIA("Cardiologia"),
    PEDIATRIA("Pediatria"),
    ORTOPEDIA("Ortopedia"),
    GINECOLOGIA("Ginecologia"),
    OFTALMOLOGIA("Oftalmologia");

    private final String description;

    Specialty(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
