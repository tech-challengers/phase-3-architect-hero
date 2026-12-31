package br.com.architecthero.notification.infrastructure.persistence.mapper;

import br.com.architecthero.notification.domain.model.AppointmentDetails;
import br.com.architecthero.notification.domain.model.EmailDelivery;
import br.com.architecthero.notification.domain.model.Notification;
import br.com.architecthero.notification.domain.model.SchedulingResponse;
import br.com.architecthero.notification.infrastructure.persistence.entity.EmailDeliveryJpaEntity;
import br.com.architecthero.notification.infrastructure.persistence.entity.NotificationJpaEntity;
import br.com.architecthero.notification.infrastructure.persistence.entity.SchedulingResponseJpaEntity;

public final class PersistenceMapper {

    private PersistenceMapper() {
    }

    public static NotificationJpaEntity toEntity(Notification n) {
        AppointmentDetails d = n.getDetails();
        NotificationJpaEntity e = new NotificationJpaEntity();
        e.setId(n.getId());
        e.setAppointmentId(n.getAppointmentId());
        e.setStartsAt(n.getStartsAt());
        e.setAppointmentStatus(n.getAppointmentStatus());
        e.setPatientName(d.patientName());
        e.setPatientEmail(d.patientEmail());
        e.setBeneficiaryName(d.beneficiaryName());
        e.setDoctorName(d.doctorName());
        e.setUnitName(d.unitName());
        e.setUnitAddress(d.unitAddress());
        e.setUnitContactEmail(d.unitContactEmail());
        e.setConfirmationStatus(n.getConfirmationStatus());
        e.setAbortedBy(n.getAbortedBy());
        e.setRespondedAt(n.getRespondedAt());
        e.setLastEventAt(n.getLastEventAt());
        e.setCorrelationId(n.getCorrelationId());
        e.setVersion(n.getVersion());
        e.setCreatedAt(n.getCreatedAt());
        e.setUpdatedAt(n.getUpdatedAt());
        return e;
    }

    public static Notification toDomain(NotificationJpaEntity e) {
        AppointmentDetails details = new AppointmentDetails(
                e.getPatientName(), e.getPatientEmail(), e.getBeneficiaryName(), e.getDoctorName(),
                e.getUnitName(), e.getUnitAddress(), e.getUnitContactEmail());
        return Notification.restore(
                e.getId(), e.getAppointmentId(), e.getStartsAt(), e.getAppointmentStatus(), details,
                e.getConfirmationStatus(), e.getAbortedBy(), e.getRespondedAt(), e.getLastEventAt(),
                e.getCorrelationId(), e.getVersion(), e.getCreatedAt(), e.getUpdatedAt());
    }

    public static EmailDeliveryJpaEntity toEntity(EmailDelivery d) {
        EmailDeliveryJpaEntity e = new EmailDeliveryJpaEntity();
        e.setId(d.getId());
        e.setNotificationId(d.getNotificationId());
        e.setType(d.getType());
        e.setStatus(d.getStatus());
        e.setDueAt(d.getDueAt());
        e.setAttempts(d.getAttempts());
        e.setLastError(d.getLastError());
        e.setSentAt(d.getSentAt());
        e.setLeaseUntil(d.getLeaseUntil());
        e.setSourceEventId(d.getSourceEventId());
        e.setCreatedAt(d.getCreatedAt());
        e.setUpdatedAt(d.getUpdatedAt());
        return e;
    }

    public static EmailDelivery toDomain(EmailDeliveryJpaEntity e) {
        return EmailDelivery.restore(
                e.getId(), e.getNotificationId(), e.getType(), e.getStatus(), e.getDueAt(), e.getAttempts(),
                e.getLastError(), e.getSentAt(), e.getLeaseUntil(), e.getSourceEventId(),
                e.getCreatedAt(), e.getUpdatedAt());
    }

    public static SchedulingResponseJpaEntity toEntity(SchedulingResponse r) {
        SchedulingResponseJpaEntity e = new SchedulingResponseJpaEntity();
        e.setId(r.getId());
        e.setNotificationId(r.getNotificationId());
        e.setResponse(r.getResponse());
        e.setStatus(r.getStatus());
        e.setAttempts(r.getAttempts());
        e.setNextAttemptAt(r.getNextAttemptAt());
        e.setLeaseUntil(r.getLeaseUntil());
        e.setLastError(r.getLastError());
        e.setDeliveredAt(r.getDeliveredAt());
        e.setCreatedAt(r.getCreatedAt());
        e.setUpdatedAt(r.getUpdatedAt());
        return e;
    }

    public static SchedulingResponse toDomain(SchedulingResponseJpaEntity e) {
        return SchedulingResponse.restore(
                e.getId(), e.getNotificationId(), e.getResponse(), e.getStatus(), e.getAttempts(),
                e.getNextAttemptAt(), e.getLeaseUntil(), e.getLastError(), e.getDeliveredAt(),
                e.getCreatedAt(), e.getUpdatedAt());
    }
}
