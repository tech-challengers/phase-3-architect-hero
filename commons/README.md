# Módulo `commons` — Guia Completo de Implementação

O módulo `commons` concentra os blocos de construção **DDD**, portas de **Clean Architecture**, **Value Objects**, **Enums**, **Exceções de Domínio**, **Contratos de Outbox & Kafka**, **RBAC/JWT** e **Regras ArchUnit** compartilhados por todos os microsserviços.

> [!NOTE]
> Este módulo é **livre de frameworks** (Spring Web, JPA, Kafka, Servlet), mantendo a camada de domínio e aplicação 100% pura e testável.

## Limites do Shared Kernel

O `commons` contém somente conceitos estáveis realmente compartilhados entre bounded contexts (por exemplo, tipos de identificador, value objects básicos, segurança e contratos de eventos). `AppointmentStatus`, `Specialty` e `AppointmentEventPayload` permanecem compartilhados porque são parte do contrato consumido por notificação e histórico; mudanças neles afetam esses consumidores e devem ser tratadas como evolução de contrato.

Entidades, políticas e casos de uso próprios do agendamento (`Appointment`, `SchedulingPolicy`, disponibilidade e regras de reagendamento) pertencem ao `scheduling-service` e não devem migrar para `commons`. Colocá-los no kernel compartilhado faria os demais serviços dependerem do modelo e das regras de um bounded context específico. Não há dependência de Spring, JPA, Servlet ou Kafka no código de produção de `commons`; as regras ArchUnit verificam sua direção arquitetural.

---

## Mapa de Pacotes

### 1. `br.com.architecthero.commons.domain.model` (DDD Building Blocks)
- `Entity<ID>`: Classe base com igualdade baseada exclusivamente em `id`, além de `createdAt` e `updatedAt`.
- `AggregateRoot<ID>`: Estende `Entity<ID>` e gerencia `DomainEvent`s via `registerEvent(...)` e `pullDomainEvents()` (para persistência transacional na Outbox).
- `ValueObject`: Interface marcadora para VOs imutáveis.
- `Identifier<T>` e `UuidId`: Identificador fortemente tipado baseado em `UUID`.
- `DomainEvent`: Contrato padrão para eventos emitidos por agregados.

### 2. `br.com.architecthero.commons.domain.exception` (Exceções de Domínio)
Todas herdam de `DomainException` (com `code`, `message` e `details`):
- `BusinessRuleException`: Violações de regra de negócio (ex.: agendamento em final de semana, fora do horário comercial, conflito de agenda do médico).
- `ValidationException`: Dados inválidos em Value Objects ou comandos.
- `EntityNotFoundException`: Entidade não encontrada.
- `ConflictException`: Conflitos de unicidade ou concorrência (ex.: e-mail duplicado).
- `UnauthorizedException` / `ForbiddenException`: Erros de autenticação e autorização RBAC.

> [!TIP]
> Na camada `infrastructure` de cada serviço REST, crie um `@RestControllerAdvice` mapeando `DomainException` para os respectivos HTTP Status (`400`, `401`, `403`, `404`, `409`, `422`).

### 3. `br.com.architecthero.commons.domain.vo` (Value Objects Compartilhados)
- `FullName`: Normaliza espaços e valida tamanho (2 a 150 caracteres).
- `Email`: Normaliza para lowercase e valida formato.
- `PhoneNumber`: Normaliza dígitos (10 a 15) e oferece `formattedBrazil()`.
- `Address`: Endereço completo para Unidades e Consultas (`street`, `number`, `complement`, `neighborhood`, `city` [Município], `state` [`BrazilianState`], `zipCode` [CEP 8 dígitos]).
- `TimeSlot`: Encapsula `LocalDateTime` e implementa:
  - `validateForScheduling()`: Bloqueia finais de semana (`WEEKEND_APPOINTMENT_NOT_ALLOWED`) e horários fora de `08:00–18:00` (`OUTSIDE_BUSINESS_HOURS`) lançando `BusinessRuleException`.
  - `validateNotInPast(LocalDateTime now)`: Impede agendamentos retroativos.
  - `overlapsWith(TimeSlot other, Duration duration)`: Verifica colisão de horários entre consultas.
- `ExamResult`: Representa exame realizado, resultado, data/hora e observações.

### 4. `br.com.architecthero.commons.domain.enums`
- `UserRole`: `MEDICO`, `ENFERMEIRA`, `PACIENTE` (com `authority()` -> `"ROLE_..."` e `fromAuthority(...)`).
- `MaritalStatus`: `SOLTEIRO`, `CASADO`, `DIVORCIADO`, `VIUVO`, `UNIAO_ESTAVEL`.
- `Specialty`: `OTORRINO`, `DERMATOLOGISTA`, `CLINICO_GERAL`, `CARDIOLOGIA`, `PEDIATRIA`, `ORTOPEDIA`, `GINECOLOGIA`, `OFTALMOLOGIA`.
- `AppointmentStatus`: `AGENDADO`, `CONFIRMADO`, `CANCELADO`, `CONCLUIDO`, `NAO_COMPARECEU`.
- `ConfirmationStatus`: `PENDENTE`, `CONFIRMADA`, `ABORTADA` (usado no `notification-service`).
- `BrazilianState`: As 27 UFs do Brasil (`AC` a `TO`).
- `AggregateType`: `USER`, `DOCTOR`, `UNIT`, `APPOINTMENT`.
- `EventOperation`: `CREATED`, `UPDATED`, `DELETED`.

### 5. `br.com.architecthero.commons.application` (Portas de Clean Architecture)
- `UseCase<I, O>`, `CommandUseCase<I>`, `QueryUseCase<O>`, `TransactionRunnerPort`: Interfaces agnósticas de framework para casos de uso e transações.
- `ClockProvider`: Abstração de relógio (`America/Sao_Paulo` por padrão) para testes determinísticos.
- `EventPublisher`: Porta de saída para envio/gravação de `DomainEvent`s.
- `PageRequest` e `PageResult<T>`: Paginação agnóstica de framework.

### 6. `br.com.architecthero.commons.security` (RBAC e JWT)
- `RoleConstants`: Constantes `"MEDICO"`, `"ENFERMEIRA"`, `"PACIENTE"` e `"ROLE_..."` para uso com `@PreAuthorize`.
- `JwtClaims`: Nomes padronizados das claims (`uid`, `name`, `email`, `role`, `token_type`).
- `AuthenticatedUser`: Record com `userId`, `name`, `email`, `role` e helpers (`hasRole`, `requireAnyRole`, `isDoctor`, `isNurse`, `isPatient`).
- `SecurityContextPort`: Porta para recuperar o usuário logado dentro dos Use Cases sem importar `SecurityContextHolder`.

### 7. `br.com.architecthero.commons.outbox` (Outbox Pattern)
- `OutboxStatus`: `PENDING`, `PROCESSING`, `PUBLISHED`, `FAILED`.
- `OutboxEventData`: Contrato imutável da tabela Outbox (`pending(...)`, `markPublished(...)`, `markFailed(...)`).

### 8. `br.com.architecthero.commons.messaging` (Kafka Topics, Retry e Payloads)
- `KafkaTopics`:
  - Principais:
    - `REGISTRATION_EVENTS = "architect-hero.registration.events"` (consumido pelo `history-service`)
    - `SCHEDULING_EVENTS = "architect-hero.scheduling.events"` (consumido pelo `notification-service` e `history-service`)
  - 4 Tópicos de Retry (consumidos por consumers regulares):
    - `HISTORY_REGISTRATION_RETRY = "architect-hero.history.registration.retry"`
    - `HISTORY_SCHEDULING_RETRY = "architect-hero.history.scheduling.retry"`
    - `NOTIFICATION_SCHEDULING_RETRY = "architect-hero.notification.scheduling.retry"`
    - `NOTIFICATION_REMINDER_RETRY = "architect-hero.notification.reminder.retry"`
  - Dead Letter Topics (`*.dlq`) e Consumer Groups (`HISTORY_CONSUMER_GROUP`, `NOTIFICATION_CONSUMER_GROUP`).
- `RetryHeaders` e `RetryPolicy`: Controle de tentativas e backoff exponencial nos consumers.
- `event/EventEnvelope<T>`: Envelope padrão com `eventId`, `eventType`, `aggregateType`, `aggregateId`, `operation`, `occurredAt`, `correlationId`, `schemaVersion` e `payload`.
- Payloads prontos: `UserEventPayload`, `DoctorEventPayload`, `UnitEventPayload`, `AppointmentEventPayload`, `AddressPayload`, `ExamResultPayload` e constantes `EventTypes`.

### 9. `br.com.architecthero.commons.architecture` (ArchUnit)
- `CleanArchitectureRules`: Fornece a suíte pronta para garantir a Clean Architecture em cada microsserviço.

#### Exemplo de Teste ArchUnit para copiar em cada microsserviço:
```java
package br.com.architecthero.scheduling;

import br.com.architecthero.commons.architecture.CleanArchitectureRules;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;

class SchedulingArchitectureTest {

    @Test
    void shouldRespectCleanArchitecture() {
        JavaClasses classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("br.com.architecthero.scheduling");

        CleanArchitectureRules.checkAll(classes, "br.com.architecthero.scheduling");
    }
}
```
