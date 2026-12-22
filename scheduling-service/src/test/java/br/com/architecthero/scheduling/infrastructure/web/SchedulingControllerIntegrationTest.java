package br.com.architecthero.scheduling.infrastructure.web;

import br.com.architecthero.commons.application.ClockProvider;
import br.com.architecthero.commons.messaging.KafkaTopics;
import br.com.architecthero.commons.messaging.event.EventTypes;
import br.com.architecthero.commons.outbox.OutboxStatus;
import br.com.architecthero.scheduling.TestFixtures;
import br.com.architecthero.scheduling.infrastructure.persistence.entity.OutboxEventJpaEntity;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.AppointmentSpringDataRepository;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.CareUnitSpringDataRepository;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.DoctorSpringDataRepository;
import br.com.architecthero.scheduling.infrastructure.persistence.repository.OutboxEventSpringDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SchedulingControllerIntegrationTest {

    @TestConfiguration
    static class FixedClockTestConfig {
        @Bean
        @Primary
        ClockProvider testClockProvider() {
            return TestFixtures.fixedClock();
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private AppointmentSpringDataRepository appointmentRepository;
    @Autowired
    private DoctorSpringDataRepository doctorRepository;
    @Autowired
    private CareUnitSpringDataRepository unitRepository;
    @Autowired
    private OutboxEventSpringDataRepository outboxRepository;

    private String doctorToken;
    private String nurseToken;
    private String patientToken;
    private UUID patientId;

    @BeforeEach
    void setUp() {
        outboxRepository.deleteAll();
        appointmentRepository.deleteAll();
        doctorRepository.deleteAll();
        unitRepository.deleteAll();

        patientId = UUID.randomUUID();
        doctorToken = "Bearer " + TestFixtures.generateJwt(TestFixtures.doctorUser());
        nurseToken = "Bearer " + TestFixtures.generateJwt(TestFixtures.nurseUser());
        patientToken = "Bearer " + TestFixtures.generateJwt(TestFixtures.patientUser(patientId));
    }

    @Test
    @DisplayName("Given unauthenticated or invalid JWT When calling protected endpoint Then returns 401 and allows public health")
    void givenUnauthenticatedOrInvalidJwtWhenCallingApiThenReturns401() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/units"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/units")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @DisplayName("Given an invalid notification-service key When posting a confirmation Then returns 403")
    void givenInvalidNotificationServiceKeyWhenPostingConfirmationThenReturnsForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/appointments/{id}/confirmation", UUID.randomUUID())
                        .header("X-Notification-Service-Key", "invalid-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "CONFIRMADO"
                                }
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("Given end-to-end hospital scheduling workflow When executing API calls Then enforces RBAC, business rules, persistence, and Outbox events")
    void givenEndToEndSchedulingWorkflowWhenExecutingThenPersistsEntitiesAndOutboxEvents() throws Exception {
        String unitRequestJson = """
                {
                  "name": "Unidade Paulista",
                  "contactEmail": "contato@paulista.med.br",
                  "phone": "1133334444",
                  "address": {
                    "street": "Av. Paulista",
                    "number": "500",
                    "complement": "Andar 3",
                    "neighborhood": "Bela Vista",
                    "city": "São Paulo",
                    "state": "SP",
                    "zipCode": "01310-000"
                  }
                }
                """;

        // PACIENTE cannot create CareUnit -> 403
        mockMvc.perform(post("/api/v1/units")
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unitRequestJson))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        // ENFERMEIRA creates CareUnit -> 201 + UNIT_CREATED outbox event
        MvcResult unitResult = mockMvc.perform(post("/api/v1/units")
                        .header(HttpHeaders.AUTHORIZATION, nurseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(unitRequestJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Unidade Paulista"))
                .andExpect(jsonPath("$.address.state").value("SP"))
                .andReturn();

        UUID unitId = UUID.fromString(objectMapper.readTree(unitResult.getResponse().getContentAsString()).get("id").asText());

        // MEDICO creates Doctor -> 201 + DOCTOR_CREATED outbox event
        UUID doctorUserId = UUID.randomUUID();
        String doctorRequestJson = """
                {
                  "userId": "%s",
                  "name": "Dr. Carlos Silva",
                  "email": "carlos@hospital.com",
                  "phone": "11988887777",
                  "crm": "CRM-SP-123456",
                  "specialty": "CARDIOLOGIA",
                  "unitId": "%s"
                }
                """.formatted(doctorUserId, unitId);

        // PACIENTE cannot create Doctor -> 403
        mockMvc.perform(post("/api/v1/doctors")
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(doctorRequestJson))
                .andExpect(status().isForbidden());

        MvcResult doctorResult = mockMvc.perform(post("/api/v1/doctors")
                        .header(HttpHeaders.AUTHORIZATION, doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(doctorRequestJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.crm").value("CRM-SP-123456"))
                .andReturn();

        UUID doctorId = UUID.fromString(objectMapper.readTree(doctorResult.getResponse().getContentAsString()).get("id").asText());

        String duplicateDoctorRequestJson = """
                {
                  "userId": "%s",
                  "name": "Dr. Carlos Silva",
                  "email": "carlos.duplicado@hospital.com",
                  "phone": "11988887777",
                  "crm": "CRM-SP-999998",
                  "specialty": "CARDIOLOGIA",
                  "unitId": "%s"
                }
                """.formatted(doctorUserId, unitId);

        mockMvc.perform(post("/api/v1/doctors")
                        .header(HttpHeaders.AUTHORIZATION, doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(duplicateDoctorRequestJson))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCTOR_USER_ALREADY_EXISTS"));
        assertThat(doctorRepository.count()).isEqualTo(1);

        // PACIENTE queries availability for Tuesday 2026-12-08
        mockMvc.perform(get("/api/v1/availability")
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .param("date", "2026-12-08")
                        .param("specialty", "CARDIOLOGIA")
                        .param("unitId", unitId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].doctorId").value(doctorId.toString()))
                .andExpect(jsonPath("$[0].availableSlots.length()").value(20));

        // Weekend appointment -> 422
        String weekendApptJson = """
                {
                  "doctorId": "%s",
                  "specialty": "CARDIOLOGIA",
                  "unitId": "%s",
                  "appointmentDateTime": "2026-12-12T10:00:00-03:00",
                  "patientId": "%s",
                  "patientEmail": "joao@email.com",
                  "patientPhone": "11999998888",
                  "beneficiaryName": "João Paciente"
                }
                """.formatted(doctorId, unitId, patientId);

        mockMvc.perform(post("/api/v1/appointments")
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(weekendApptJson))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("WEEKEND_APPOINTMENT_NOT_ALLOWED"));

        // Valid appointment -> 201
        String validApptJson = """
                {
                  "doctorId": "%s",
                  "specialty": "CARDIOLOGIA",
                  "unitId": "%s",
                  "appointmentDateTime": "2026-12-08T14:30:00-03:00",
                  "patientId": "%s",
                  "patientEmail": "joao@email.com",
                  "patientPhone": "11999998888",
                  "beneficiaryName": "João Paciente"
                }
                """.formatted(doctorId, unitId, patientId);

        MvcResult apptResult = mockMvc.perform(post("/api/v1/appointments")
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validApptJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andReturn();

        UUID appointmentId = UUID.fromString(objectMapper.readTree(apptResult.getResponse().getContentAsString()).get("id").asText());

        // Duplicate conflicting appointment -> 409
        mockMvc.perform(post("/api/v1/appointments")
                        .header(HttpHeaders.AUTHORIZATION, nurseToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validApptJson))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOCTOR_SLOT_CONFLICT"));

        // PACIENTE gets own appointment -> 200 and lists -> 1 item
        mockMvc.perform(get("/api/v1/appointments/{id}", appointmentId)
                        .header(HttpHeaders.AUTHORIZATION, patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(appointmentId.toString()));

        mockMvc.perform(get("/api/v1/appointments")
                        .header(HttpHeaders.AUTHORIZATION, patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        // MEDICO updates appointment to CONCLUIDO with exam results -> 200
        String updateApptJson = """
                {
                  "appointmentDateTime": "2026-12-08T14:30:00-03:00",
                  "status": "CONCLUIDO",
                  "exams": [
                    {
                      "examName": "Eletrocardiograma",
                      "result": "Normal",
                      "performedAt": "2026-12-08T14:45:00-03:00",
                      "notes": "Paciente estável"
                    }
                  ]
                }
                """;

        mockMvc.perform(put("/api/v1/appointments/{id}", appointmentId)
                        .header(HttpHeaders.AUTHORIZATION, doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateApptJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONCLUIDO"))
                .andExpect(jsonPath("$.exams[0].examName").value("Eletrocardiograma"));

        // Create second appointment and cancel it via DELETE -> 204
        String secondApptJson = """
                {
                  "doctorId": "%s",
                  "specialty": "CARDIOLOGIA",
                  "unitId": "%s",
                  "appointmentDateTime": "2026-12-08T16:00:00-03:00",
                  "patientId": "%s",
                  "patientEmail": "joao@email.com",
                  "patientPhone": "11999998888",
                  "beneficiaryName": "João Paciente"
                }
                """.formatted(doctorId, unitId, patientId);

        MvcResult secondApptResult = mockMvc.perform(post("/api/v1/appointments")
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(secondApptJson))
                .andExpect(status().isCreated())
                .andReturn();

        UUID secondApptId = UUID.fromString(objectMapper.readTree(secondApptResult.getResponse().getContentAsString()).get("id").asText());

        MvcResult rescheduleResult = mockMvc.perform(put("/api/v1/appointments/{id}", secondApptId)
                        .header(HttpHeaders.AUTHORIZATION, patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "appointmentDateTime": "2026-12-08T16:30:00-03:00",
                                  "status": "AGENDADO"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AGENDADO"))
                .andReturn();
        UUID rescheduledApptId = UUID.fromString(
                objectMapper.readTree(rescheduleResult.getResponse().getContentAsString()).get("id").asText()
        );
        assertThat(rescheduledApptId).isNotEqualTo(secondApptId);
        assertThat(appointmentRepository.findById(secondApptId).orElseThrow().getStatus())
                .isEqualTo(br.com.architecthero.commons.domain.enums.AppointmentStatus.CANCELADO);

        mockMvc.perform(post("/api/v1/appointments/{id}/confirmation", rescheduledApptId)
                        .header("X-Notification-Service-Key", "test-notification-service-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "CONFIRMADO"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMADO"));

        mockMvc.perform(delete("/api/v1/appointments/{id}", rescheduledApptId)
                        .header(HttpHeaders.AUTHORIZATION, patientToken))
                .andExpect(status().isNoContent());

        // Verify Outbox events recorded in the same database
        List<OutboxEventJpaEntity> outboxEvents = outboxRepository.findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        assertThat(outboxEvents).hasSize(9);
        assertThat(outboxEvents).extracting(OutboxEventJpaEntity::getEventType).containsExactly(
                EventTypes.UNIT_CREATED,
                EventTypes.DOCTOR_CREATED,
                EventTypes.APPOINTMENT_CREATED,
                EventTypes.APPOINTMENT_UPDATED,
                EventTypes.APPOINTMENT_CREATED,
                EventTypes.APPOINTMENT_DELETED,
                EventTypes.APPOINTMENT_CREATED,
                EventTypes.APPOINTMENT_UPDATED,
                EventTypes.APPOINTMENT_DELETED
        );
        assertThat(outboxEvents.get(0).getTopic()).isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(outboxEvents.get(1).getTopic()).isEqualTo(KafkaTopics.REGISTRATION_EVENTS);
        assertThat(outboxEvents.get(2).getTopic()).isEqualTo(KafkaTopics.SCHEDULING_EVENTS);

        JsonNode envelopeNode = objectMapper.readTree(outboxEvents.get(3).getPayload());
        assertThat(envelopeNode.get("payload").get("exams").get(0).get("examName").asText())
                .isEqualTo("Eletrocardiograma");
    }

    @Test
    @DisplayName("Given invalid payloads or non-existent IDs When calling REST API Then returns 400 and 404 JSON errors")
    void givenInvalidInputsOrMissingIdsWhenCallingApiThenReturns400And404() throws Exception {
        mockMvc.perform(get("/api/v1/appointments/{id}", UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, doctorToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENTITY_NOT_FOUND"));

        mockMvc.perform(post("/api/v1/units")
                        .header(HttpHeaders.AUTHORIZATION, doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REQUEST_VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors").isArray());

        mockMvc.perform(post("/api/v1/units")
                        .header(HttpHeaders.AUTHORIZATION, doctorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(get("/api/v1/availability")
                        .header(HttpHeaders.AUTHORIZATION, patientToken))
                .andExpect(status().isBadRequest());
    }
}
