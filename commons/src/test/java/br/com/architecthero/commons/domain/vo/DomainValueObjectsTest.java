package br.com.architecthero.commons.domain.vo;

import br.com.architecthero.commons.domain.enums.BrazilianState;
import br.com.architecthero.commons.domain.exception.BusinessRuleException;
import br.com.architecthero.commons.domain.exception.ValidationException;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DomainValueObjectsTest {

    @Test
    void shouldNormalizeAndValidateFullName() {
        FullName name = new FullName("  Maria   da   Silva  ");
        assertThat(name.value()).isEqualTo("Maria da Silva");

        assertThatThrownBy(() -> new FullName(" "))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> new FullName("A"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void shouldNormalizeAndValidateEmail() {
        Email email = new Email("  Medico.Teste@Clinica.COM.BR ");
        assertThat(email.value()).isEqualTo("medico.teste@clinica.com.br");

        assertThatThrownBy(() -> new Email("invalido"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void shouldNormalizeAndFormatPhoneNumber() {
        PhoneNumber mobile = new PhoneNumber("(11) 98765-4321");
        assertThat(mobile.value()).isEqualTo("11987654321");
        assertThat(mobile.formattedBrazil()).isEqualTo("(11) 98765-4321");

        assertThatThrownBy(() -> new PhoneNumber("12345"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void shouldValidateAndFormatAddress() {
        Address address = new Address(
                "Av. Paulista",
                "1000",
                "Conj 42",
                "Bela Vista",
                "São Paulo",
                BrazilianState.SP,
                "01310-100"
        );

        assertThat(address.zipCode()).isEqualTo("01310100");
        assertThat(address.formattedZipCode()).isEqualTo("01310-100");
        assertThat(address.singleLine()).contains("São Paulo/SP");

        assertThatThrownBy(() -> new Address("Rua A", "1", null, "Centro", "SP", BrazilianState.SP, "123"))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void shouldValidateBusinessHoursAndRejectWeekendsForTimeSlot() {
        // Quarta-feira às 10:00 -> válido
        TimeSlot validSlot = new TimeSlot(LocalDateTime.of(2026, 12, 2, 10, 0));
        assertThatCode(validSlot::validateForScheduling).doesNotThrowAnyException();

        // Sábado às 10:00 -> proibido
        TimeSlot saturdaySlot = new TimeSlot(LocalDateTime.of(2026, 12, 5, 10, 0));
        assertThatThrownBy(saturdaySlot::validateForScheduling)
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code")
                .isEqualTo("WEEKEND_APPOINTMENT_NOT_ALLOWED");

        // Quarta-feira às 19:00 -> fora do horário comercial
        TimeSlot afterHoursSlot = new TimeSlot(LocalDateTime.of(2026, 12, 2, 19, 0));
        assertThatThrownBy(afterHoursSlot::validateForScheduling)
                .isInstanceOf(BusinessRuleException.class)
                .extracting("code")
                .isEqualTo("OUTSIDE_BUSINESS_HOURS");
    }

    @Test
    void shouldDetectOverlappingTimeSlots() {
        TimeSlot slot1 = new TimeSlot(LocalDateTime.of(2026, 12, 2, 10, 0));
        TimeSlot slot2 = new TimeSlot(LocalDateTime.of(2026, 12, 2, 10, 15));
        TimeSlot slot3 = new TimeSlot(LocalDateTime.of(2026, 12, 2, 10, 30));

        assertThat(slot1.overlapsWith(slot2, Duration.ofMinutes(30))).isTrue();
        assertThat(slot1.overlapsWith(slot3, Duration.ofMinutes(30))).isFalse();
    }

    @Test
    void shouldValidateExamResult() {
        ExamResult exam = new ExamResult(
                "Audiometria",
                "Normal",
                LocalDateTime.of(2026, 12, 1, 14, 0),
                "Sem alterações"
        );
        assertThat(exam.examName()).isEqualTo("Audiometria");

        assertThatThrownBy(() -> new ExamResult(" ", "Normal", LocalDateTime.now(), null))
                .isInstanceOf(ValidationException.class);
    }
}
