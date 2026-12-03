# `auth-service` — Microsserviço 1 (`@Nico`)

## Responsabilidades
- CRUD completo de usuários (`nome`, `email`, `senha`, `role` [`MEDICO`, `ENFERMEIRA`, `PACIENTE`], `dataNascimento`, `estadoCivil`, `telefone`).
- Endpoint `/auth` (login/refresh) com emissão de JWT contendo as claims definidas em `JwtClaims` (`commons`).
- Autorização baseada em RBAC (`UserRole` e `RoleConstants`).
- **Banco de Dados:** Compartilha o mesmo PostgreSQL do `scheduling-service` (coordenar migrations Flyway com schemas ou tabelas dedicadas, ex.: `users`).
- **Eventos de Cadastro:** Ao criar/atualizar/deletar usuário, registrar evento na tabela `outbox` (`EventTypes.USER_CREATED`, `USER_UPDATED`, `USER_DELETED` + `UserEventPayload`) para propagação via `event-producer-service` ao `history-service`.

## API-First (OpenAPI Generator)
- Contrato: [`src/main/resources/openapi/auth-api.yaml`](src/main/resources/openapi/auth-api.yaml)
- Interfaces e DTOs gerados em `br.com.architecthero.auth.infrastructure.web.{api,dto}` (Spring Boot 4 + Jackson 3).

## Pacote Base Recomendado
`br.com.architecthero.auth` (`domain`, `application`, `infrastructure`)

## Principais Itens do `commons` Utilizados
- `AggregateRoot`, `UuidId`, `FullName`, `Email`, `PhoneNumber`
- `UserRole`, `MaritalStatus`, `RoleConstants`, `JwtClaims`, `AuthenticatedUser`, `SecurityContextPort`
- `OutboxEventData`, `EventEnvelope`, `UserEventPayload`, `EventTypes`, `KafkaTopics.REGISTRATION_EVENTS`
- `CleanArchitectureRules` (nos testes com ArchUnit)
