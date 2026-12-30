# `notification-service` — Microsserviço 4 (`@Fabricio Moreira Pedroso`)

## Responsabilidades
- Consumir eventos do tópico `KafkaTopics.SCHEDULING_EVENTS` (`AppointmentEventPayload`).
- Persistir projeção local de notificação com nome do médico, unidade, data/hora, e-mail do paciente, endereço da consulta e coluna de confirmação (`ConfirmationStatus`: `PENDENTE`, `CONFIRMADA`, `ABORTADA`).
- Enviar **e-mail SMTP** com link de confirmação/abortamento (exposto via endpoint REST no serviço). SMS está previsto como extensão futura, mas não é implementado nesta versão.
- Após a resposta do paciente, enviar o novo status ao `scheduling-service` em `POST /api/v1/appointments/{appointmentId}/confirmation`, mapeando `CONFIRMADA` para `CONFIRMADO` e `ABORTADA` para `CANCELADO`. Usar o identificador atual do agendamento e o header `X-Notification-Service-Key`, configurado com o mesmo segredo `NOTIFICATION_CALLBACK_SECRET`.
- **Scheduler:** Consultar periodicamente consultas próximas para disparar lembretes automáticos.
- **Retry com Consumer Regular:** Em caso de falha no processamento, republicar no tópico `KafkaTopics.NOTIFICATION_SCHEDULING_RETRY` / `NOTIFICATION_REMINDER_RETRY` utilizando `RetryHeaders` e `RetryPolicy`, encaminhando para `NOTIFICATION_SCHEDULING_DLQ` após esgotar tentativas.

## API-First (OpenAPI Generator)
- Contrato: [`src/main/resources/openapi/notification-api.yaml`](src/main/resources/openapi/notification-api.yaml)
- Interfaces e DTOs gerados em `br.com.architecthero.notification.infrastructure.web.{api,dto}` (Spring Boot 4 + Jackson 3).

## Pacote Base Recomendado
`br.com.architecthero.notification` (`domain`, `application`, `infrastructure`)

## Principais Itens do `commons` Utilizados
- `ConfirmationStatus` (`PENDENTE`, `CONFIRMADA`, `ABORTADA`), `Specialty`, `ClockProvider`
- `KafkaTopics` (`SCHEDULING_EVENTS`, `NOTIFICATION_SCHEDULING_RETRY`, `NOTIFICATION_REMINDER_RETRY`, `NOTIFICATION_SCHEDULING_DLQ`, `NOTIFICATION_CONSUMER_GROUP`)
- `RetryHeaders`, `RetryPolicy`, `EventEnvelope`, `AppointmentEventPayload`
- `CleanArchitectureRules`
