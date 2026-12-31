package br.com.architecthero.notification.application.usecase;

import br.com.architecthero.commons.domain.enums.AppointmentStatus;
import br.com.architecthero.commons.domain.exception.EntityNotFoundException;
import br.com.architecthero.notification.application.model.NotificationView;
import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.infrastructure.security.HmacResponseTokenAdapter;
import br.com.architecthero.notification.support.Fakes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ViewNotificationUseCaseTest {

    private static final Instant NOW = Instant.parse("2026-03-10T15:00:00Z");
    private static final Instant STARTS_AT = NOW.plus(Duration.ofDays(3));

    private final HmacResponseTokenAdapter tokens = new HmacResponseTokenAdapter("segredo-de-teste");
    private Fakes.MutableClock clock;
    private Fakes.InMemoryNotifications notifications;
    private ViewNotificationUseCase useCase;
    private Notification notification;

    @BeforeEach
    void setUp() {
        clock = new Fakes.MutableClock(NOW);
        notifications = new Fakes.InMemoryNotifications();
        useCase = new ViewNotificationUseCase(notifications, tokens, clock);
        notification = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "João Filho", "Dra. Ana", "Unidade",
                        "Rua A, 10", "unidade@example.test"),
                NOW, "corr", NOW));
    }

    private NotificationView view() {
        return useCase.execute(new ViewNotificationUseCase.Query(notification.getId(), tokens.generate(notification.getId())));
    }

    @Test
    void ca03_openingTheLinkOnlyShowsTheDataAndChangesNothing() {
        NotificationView view = view();

        assertThat(view.state()).isEqualTo(NotificationView.State.AWAITING_RESPONSE);
        assertThat(view.patientName()).isEqualTo("Maria");
        assertThat(view.beneficiaryName()).isEqualTo("João Filho");
        assertThat(view.doctorName()).isEqualTo("Dra. Ana");
        assertThat(view.appointmentDateTime().toInstant()).isEqualTo(STARTS_AT);
        assertThat(notification.getConfirmationStatus().name()).isEqualTo("PENDENTE");
        assertThat(notification.getRespondedAt()).isNull();
        assertThat(notification.getVersion()).isNull();
    }

    @Test
    void invalidTokenAndUnknownNotificationLookTheSame() {
        assertThatThrownBy(() -> useCase.execute(new ViewNotificationUseCase.Query(notification.getId(), "errado")))
                .isInstanceOf(EntityNotFoundException.class);
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> useCase.execute(new ViewNotificationUseCase.Query(unknown, tokens.generate(unknown))))
                .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void beneficiaryIsHiddenWhenSameAsThePatient() {
        notification.applyUpdate(STARTS_AT, AppointmentStatus.AGENDADO,
                new AppointmentDetails("Maria", "maria@example.test", "Maria", "Dra. Ana", "Unidade", "Rua A", "u@example.test"),
                NOW.plusSeconds(1), "corr", NOW);
        assertThat(view().beneficiaryName()).isNull();
    }

    @Test
    void confirmedAndAbortedShowTheirFinalState() {
        notification.confirm(NOW);
        assertThat(view().state()).isEqualTo(NotificationView.State.CONFIRMED);
        assertThat(view().unitContactEmail()).isEqualTo("unidade@example.test");

        Notification other = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO, notification.getDetails(), NOW, "c", NOW));
        other.abort(NOW);
        assertThat(useCase.execute(new ViewNotificationUseCase.Query(other.getId(), tokens.generate(other.getId()))).state())
                .isEqualTo(NotificationView.State.ABORTED);
    }

    @Test
    void cancelledClosedAndStartedAppointmentsAreRefusedWithAClearMessage() {
        notification.cancelByScheduling(NOW.plusSeconds(1), "c", NOW);
        NotificationView cancelled = view();
        assertThat(cancelled.state()).isEqualTo(NotificationView.State.REFUSED);
        assertThat(cancelled.refusalCode()).isEqualTo("APPOINTMENT_CANCELLED");
        assertThat(cancelled.refusalMessage()).isNotBlank();

        Notification closed = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.CONCLUIDO, notification.getDetails(), NOW, "c", NOW));
        assertThat(useCase.execute(new ViewNotificationUseCase.Query(closed.getId(), tokens.generate(closed.getId())))
                .refusalCode()).isEqualTo("APPOINTMENT_CLOSED");

        Notification started = notifications.save(Notification.create(UUID.randomUUID(), UUID.randomUUID(), STARTS_AT,
                AppointmentStatus.AGENDADO, notification.getDetails(), NOW, "c", NOW));
        clock.set(STARTS_AT);
        assertThat(useCase.execute(new ViewNotificationUseCase.Query(started.getId(), tokens.generate(started.getId())))
                .refusalCode()).isEqualTo("APPOINTMENT_STARTED");
    }
}
