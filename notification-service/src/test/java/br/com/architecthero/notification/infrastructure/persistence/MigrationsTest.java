package br.com.architecthero.notification.infrastructure.persistence;

import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class MigrationsTest {

    @Container
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    private JdbcTemplate jdbc;

    @BeforeEach
    void migrateEmptyDatabase() throws Exception {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
        SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(ds);
        liquibase.setChangeLog("classpath:db/changelog/db.changelog-master.xml");
        liquibase.setDropFirst(true);
        liquibase.afterPropertiesSet();
        jdbc = new JdbcTemplate(ds);
    }

    @Test
    void createsTheFourTables() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = 'public'", String.class);
        assertThat(tables).contains("notification", "email_delivery", "scheduling_response", "processed_event");
    }

    @Test
    void appointmentIsUniquePerNotification() {
        UUID appointmentId = UUID.randomUUID();
        insertNotification(UUID.randomUUID(), appointmentId);
        assertThatThrownBy(() -> insertNotification(UUID.randomUUID(), appointmentId))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void oneEmailOfEachTypePerNotification() {
        UUID notificationId = UUID.randomUUID();
        insertNotification(notificationId, UUID.randomUUID());
        insertEmail(notificationId, "CONFIRMACAO");
        insertEmail(notificationId, "LEMBRETE");
        assertThatThrownBy(() -> insertEmail(notificationId, "CONFIRMACAO"))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void oneSchedulingResponsePerNotification() {
        UUID notificationId = UUID.randomUUID();
        insertNotification(notificationId, UUID.randomUUID());
        insertResponse(notificationId);
        assertThatThrownBy(() -> insertResponse(notificationId))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void processedEventIdIsPrimaryKey() {
        UUID eventId = UUID.randomUUID();
        String sql = "INSERT INTO processed_event (event_id, appointment_id, processed_at) VALUES (?, ?, now())";
        jdbc.update(sql, eventId, UUID.randomUUID());
        assertThatThrownBy(() -> jdbc.update(sql, eventId, UUID.randomUUID()))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void abortedByMustMatchAbortedStatus() {
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE notification SET confirmation_status = 'ABORTADA' WHERE id = ?",
                insertNotification(UUID.randomUUID(), UUID.randomUUID())))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void emailRequiresExistingNotification() {
        assertThatThrownBy(() -> insertEmail(UUID.randomUUID(), "CONFIRMACAO"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertNotification(UUID id, UUID appointmentId) {
        jdbc.update("""
                INSERT INTO notification (id, appointment_id, starts_at, appointment_status, patient_name,
                    patient_email, confirmation_status, last_event_at, created_at, updated_at)
                VALUES (?, ?, now(), 'AGENDADO', 'Paciente', 'p@example.test', 'PENDENTE', now(), now(), now())
                """, id, appointmentId);
        return id;
    }

    private void insertEmail(UUID notificationId, String type) {
        jdbc.update("""
                INSERT INTO email_delivery (id, notification_id, type, status, due_at, created_at, updated_at)
                VALUES (?, ?, ?, 'PENDENTE', now(), now(), now())
                """, UUID.randomUUID(), notificationId, type);
    }

    private void insertResponse(UUID notificationId) {
        jdbc.update("""
                INSERT INTO scheduling_response (id, notification_id, response, status, next_attempt_at, created_at, updated_at)
                VALUES (?, ?, 'CONFIRMADO', 'PENDENTE', now(), now(), now())
                """, UUID.randomUUID(), notificationId);
    }
}
