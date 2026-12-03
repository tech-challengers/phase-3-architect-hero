# `event-producer-service` — Microsserviço 3 (`@Mayara Vieira da Silva`)

## Responsabilidades
- **Outbox Pattern + Polling:** Ler periodicamente os registros `PENDING` (e `FAILED` elegíveis) da tabela `outbox_events` no banco do `scheduling-service`.
- Montar o `EventEnvelope` quando necessário (ou publicar o JSON já estruturado) e enviar ao Kafka:
  - `KafkaTopics.REGISTRATION_EVENTS`: Eventos de `USER`, `DOCTOR` e `UNIT` (`CREATED`, `UPDATED`, `DELETED`).
  - `KafkaTopics.SCHEDULING_EVENTS`: Eventos de `APPOINTMENT` (`CREATED`, `UPDATED`, `DELETED`).
- Atualizar o status do registro na tabela Outbox para `PUBLISHED` ou `FAILED` (incrementando `retryCount`).

## Pacote Base Recomendado
`br.com.architecthero.producer` (`domain`, `application`, `infrastructure`)

## Principais Itens do `commons` Utilizados
- `OutboxEventData`, `OutboxStatus`, `AggregateType`, `EventOperation`
- `KafkaTopics` (`REGISTRATION_EVENTS`, `SCHEDULING_EVENTS`, `resolveMainTopic(...)`)
- `EventEnvelope`, `EventTypes`
- `CleanArchitectureRules`
