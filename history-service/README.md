# `history-service` — Microsserviço 5 (`@Lucca Lima de Olivera`)

## Responsabilidades
- Consumir os **dois tópicos principais**:
  - `KafkaTopics.REGISTRATION_EVENTS`: Cadastro/atualização/deleção de `USER`, `DOCTOR` e `UNIT`.
  - `KafkaTopics.SCHEDULING_EVENTS`: Agendamentos (`APPOINTMENT` com exames realizados, médico, unidade, endereço, paciente e beneficiário).
- **Retry com Consumer Regular:** Se ocorrer erro (ex.: evento de agendamento chegar antes do médico/unidade existir na base local do Histórico), republicar no respectivo tópico de retry (`KafkaTopics.HISTORY_SCHEDULING_RETRY` ou `KafkaTopics.HISTORY_REGISTRATION_RETRY`) usando `RetryHeaders` e `RetryPolicy`.
- **Modelo Relacional Desacoplado (Consistência Eventual):**
  - Armazenar tabelas próprias (`users_projection`, `doctors_projection`, `units_projection`, `addresses`, `appointments_history`, `exam_results`) indexadas pelo UUID de origem (`external_id` / `doctorId` / `unitId` / `patientId`) e idempotência por `eventId`.

## API-First (OpenAPI Generator)
- Contrato: [`src/main/resources/openapi/history-api.yaml`](src/main/resources/openapi/history-api.yaml)
- Interfaces e DTOs gerados em `br.com.architecthero.history.infrastructure.web.{api,dto}` (Spring Boot 4 + Jackson 3).

## Pacote Base Recomendado
`br.com.architecthero.history` (`domain`, `application`, `infrastructure`)

## Principais Itens do `commons` Utilizados
- `KafkaTopics` (`REGISTRATION_EVENTS`, `SCHEDULING_EVENTS`, `HISTORY_REGISTRATION_RETRY`, `HISTORY_SCHEDULING_RETRY`, `HISTORY_CONSUMER_GROUP`)
- `RetryHeaders`, `RetryPolicy`, `EventEnvelope`
- `UserEventPayload`, `DoctorEventPayload`, `UnitEventPayload`, `AppointmentEventPayload`, `AddressPayload`, `ExamResultPayload`
- `Specialty`, `AppointmentStatus`, `UserRole`, `BrazilianState`
- `CleanArchitectureRules`
