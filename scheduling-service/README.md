# `scheduling-service` — Microsserviço 2 (`@Caio Soares Paiva`)

## Responsabilidades
- Gestão de **Médicos**, **Especialidades** (`OTORRINO`, `DERMATOLOGISTA`, etc.), **Unidades** (com e-mail de contato) e **Endereços** (tabela separada com Município e Estado/`BrazilianState`).
- Gestão de **Agendamentos** com dados do paciente, beneficiário e lista de `ExamResult`.
- **Regras de Negócio:**
  - Não permitir agendar em finais de semana ou fora do horário comercial (`TimeSlot.validateForScheduling()`).
  - Não permitir conflito de disponibilidade: se um agendamento já existe para um médico/especialidade/data-hora, disparar `ConflictException` ou `BusinessRuleException`.
  - Endpoint para consultar datas e médicos disponíveis.
  - Controle de acesso por RBAC roles (`MEDICO`, `ENFERMEIRA`, `PACIENTE`).
- **Outbox Transacional:** Salvar a entidade de domínio (`APPOINTMENT`, `DOCTOR`, `UNIT`) e o registro na tabela `outbox_events` (`OutboxEventData`) na **mesma transação `@Transactional`**.
- **ArchUnit:** Já configurado no `pom.xml` para validar Clean Architecture com `CleanArchitectureRules`.

## API-First (OpenAPI Generator)
- Contrato: [`src/main/resources/openapi/scheduling-api.yaml`](src/main/resources/openapi/scheduling-api.yaml)
- Interfaces e DTOs gerados em `br.com.architecthero.scheduling.infrastructure.web.{api,dto}` (Spring Boot 4 + Jackson 3).

## Pacote Base Recomendado
`br.com.architecthero.scheduling` (`domain`, `application`, `infrastructure`)

## Principais Itens do `commons` Utilizados
- `AggregateRoot`, `TimeSlot`, `Address`, `Email`, `PhoneNumber`, `ExamResult`, `Specialty`, `AppointmentStatus`
- `BusinessRuleException`, `ConflictException`, `EntityNotFoundException`
- `RoleConstants`, `AuthenticatedUser`, `SecurityContextPort`
- `OutboxEventData`, `EventEnvelope`, `AppointmentEventPayload`, `DoctorEventPayload`, `UnitEventPayload`, `KafkaTopics`
- `CleanArchitectureRules`

## Execução local com H2

O perfil `local` usa H2 persistido em `scheduling-service/data/scheduling`, executa
as migrations Liquibase e inclui uma unidade e um médico de demonstração. Ele
também desabilita autenticação e autorização para uso exclusivamente local.

```bash
mvn -pl scheduling-service -am package
java -jar scheduling-service/target/scheduling-service-1.0.0-SNAPSHOT.jar --spring.profiles.active=local
```

A API fica em `http://localhost:8082`; a interface Swagger fica em
`http://localhost:8082/swagger-ui/index.html`. Importe
[`postman/scheduling-service.postman_collection.json`](postman/scheduling-service.postman_collection.json)
no Postman para percorrer os endpoints com requests e corpos de exemplo.

Os testes de integração de segurança usam `test` e H2 em memória. O perfil
agrupado `test-no-security` (inclui `test` e `no-security`) libera os endpoints
e injeta um usuário de teste para validar fluxos sem JWT; ambos têm cobertura.
