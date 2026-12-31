# `notification-service` — Microsserviço 4 (`@Fabricio Moreira Pedroso`)

Avisa o paciente por e-mail sobre a consulta, deixa que ele confirme ou aborte a presença por um link, lembra 24 horas antes e comunica a resposta ao `scheduling-service`.

## Responsabilidades
- Consumir os eventos de agendamento do tópico `KafkaTopics.SCHEDULING_EVENTS` (`AppointmentEventPayload`), processando cada `eventId` uma única vez e ignorando eventos mais antigos que o último já aplicado para a mesma consulta.
- Enviar o **e-mail de confirmação** com os dados da consulta e o link para confirmar ou abortar. O link funciona sem login e é protegido por um token (veja [Link de resposta](#link-de-resposta)).
- Enviar o **lembrete** 24 horas antes da consulta. Quem ainda não respondeu recebe o link; quem já confirmou recebe o contato da unidade.
- Enviar o **aviso de cancelamento** quando o Scheduling cancela a consulta (veja [Cancelamento](#cancelamento)).
- Registrar a resposta do paciente (`ConfirmationStatus`: `PENDENTE`, `CONFIRMADA`, `ABORTADA`) e **comunicá-la ao Scheduling**, em segundo plano, por REST.
- Tratar falhas com retry e DLQ, sem perder notificações e sem travar a fila por causa de um evento inválido.

SMS está **previsto como extensão futura, mas não é implementado** nesta versão. Veja [Extensão futura: SMS](#extensão-futura-sms).

## Fluxo

```mermaid
flowchart LR
    K1(("scheduling.events")) --> C["Consumer"]
    C --> DB[("PostgreSQL")]
    C --> M["E-mail (SMTP)"]
    J1["Job de lembretes<br/>1 min"] --> DB
    J1 --> M
    M -->|falha| R(("Tópicos de retry"))
    R --> RC["Consumers de retry"]
    RC --> M
    RC -->|limite atingido| D(("DLQ"))
    P["Paciente"] -->|abre o link e responde| W["API e página"]
    W --> DB
    J2["Job de respostas<br/>10 s"] --> DB
    J2 -->|REST| S["scheduling-service"]
```

Duas ideias sustentam o desenho:

1. **Primeiro salvar, depois enviar.** Nenhum e-mail nem chamada ao Scheduling sai antes de a intenção estar no banco. Uma queda nunca perde trabalho.
2. **E-mail que falha vai para o Kafka; chamada ao Scheduling que falha fica no banco.** Os e-mails seguem os tópicos de retry; as respostas ao Scheduling são repetidas por um job.

### Cancelamento
O cancelamento é detectado por `APPOINTMENT_DELETED` ou por qualquer evento com status `CANCELADO`. A notificação vira `ABORTADA` e os e-mails que ainda não saíram, inclusive o lembrete, são descartados. O paciente recebe o aviso de cancelamento **apenas** se a consulta ainda não começou, se ele mesmo não abortou pelo link e se algum e-mail sobre a consulta já foi enviado (ou está em envio). Uma consulta remarcada chega como o cancelamento da original e a criação de outra, com novo ID; as duas são independentes e funcionam em qualquer ordem.

### Link de resposta
- Formato: `{APP_PUBLIC_BASE_URL}/api/v1/notifications/{notificationId}?token={token}`.
- O token é o HMAC-SHA256 do `notificationId` com `NOTIFICATION_TOKEN_SECRET`: não precisa ser guardado, é o mesmo em todos os e-mails da notificação e é comparado em tempo constante. Trocar o segredo invalida os links já enviados.
- Abrir o link **só mostra** os dados e os botões; filtros de e-mail costumam abrir links automaticamente. A resposta só é registrada pelos `POST`.
- A resposta do paciente é definitiva: depois de confirmar, ele não aborta pelo link (a página mostra o contato da unidade), e depois de abortar, não confirma. Repetir a mesma resposta mostra sucesso e não gera novo efeito.
- Consulta cancelada, encerrada ou já iniciada (horário atual igual ou posterior ao da consulta) tem o link recusado.
- As respostas da API trazem `Cache-Control: no-store` e `Referrer-Policy: no-referrer`, para o token não vazar.

## API (API-First com OpenAPI Generator)
Contrato: [`src/main/resources/openapi/notification-api.yaml`](src/main/resources/openapi/notification-api.yaml). Interfaces e DTOs são gerados em `br.com.architecthero.notification.infrastructure.web.{api,dto}` (Spring Boot 4 + Jackson 3).

| Chamada | Uso | Respostas |
|---|---|---|
| `GET /api/v1/notifications/{notificationId}?token=` | Link do e-mail: página HTML | `200` página; `404` link inválido; `409` link recusado |
| `POST /api/v1/notifications/{notificationId}/confirm?token=` | Botão Confirmar | `200` JSON; `404` link inválido; `409` recusada |
| `POST /api/v1/notifications/{notificationId}/abort?token=` | Botão Abortar | `200` JSON; `404` link inválido; `409` recusada |

O `409` traz `code`, `message` e, quando existe, `unitContactEmail`. Token incorreto e notificação inexistente têm a mesma resposta (`404`), para não revelar quais IDs existem. Também estão disponíveis `/actuator/health` e o Swagger UI.

## Comunicação com o Scheduling
Um job a cada 10 segundos reserva as respostas pendentes e chama `POST /api/v1/appointments/{appointmentId}/confirmation` com `{"status": "CONFIRMADO"}` (confirmou) ou `{"status": "CANCELADO"}` (abortou), usando o `appointmentId` da notificação e o header `X-Notification-Service-Key` com o valor de `NOTIFICATION_CALLBACK_SECRET` (o mesmo configurado no Scheduling). O paciente nunca espera essa chamada.

| Resposta do Scheduling | O que o Notification faz |
|---|---|
| `200` | Marca a resposta como `ENTREGUE` (repetir a chamada é seguro: o Scheduling devolve `200` se já estiver nesse status) |
| `404`, `422` | `RECUSADA`, com o motivo, sem repetir (consulta inexistente, cancelada ou encerrada) |
| `400` | `RECUSADA`, com erro em log: indica defeito do próprio Notification |
| `403` | Repete, com erro de configuração em log (segredo diferente nos dois serviços) |
| `5xx` ou sem resposta | Repete, com espera crescente: 30 s, 1 min, 2 min, 4 min e depois 5 min |
| A consulta começou antes da entrega | `EXPIRADA`, com erro em log |

O segredo nunca aparece em logs nem em mensagens de erro, e o cliente não segue redirecionamentos. **O endpoint `/confirmation` do Scheduling não deve ser publicado no API Gateway**: ele altera consultas e é protegido só por esse segredo.

## Retry e DLQ
A política é própria do serviço: **8 tentativas** no total, com esperas de 30 s, 1 min, 2 min, 4 min e 5 min (três vezes), cobrindo cerca de 20 minutos de indisponibilidade. Os valores são configuráveis ([Variáveis](#variáveis-de-ambiente)).

| Tópico (`KafkaTopics`) | Conteúdo |
|---|---|
| `SCHEDULING_EVENTS` | Entrada: eventos de agendamento |
| `NOTIFICATION_SCHEDULING_RETRY` | Falha temporária no envio de um e-mail de um evento: a mensagem original, com a mesma chave |
| `NOTIFICATION_REMINDER_RETRY` | Falha temporária no envio de um lembrete: o ID do e-mail |
| `NOTIFICATION_SCHEDULING_DLQ` | Evento inválido ou ilegível (direto, sem retentativa) e mensagens que esgotaram as tentativas |

- Os cabeçalhos (`RetryHeaders`) levam tentativa, limite, tópico de origem, **tipo** do erro, próximo horário e `correlationId`. Nunca levam dados pessoais.
- O consumer de retry espera o horário combinado (no máximo 30 s por verificação) e tenta de novo. Antes de cada tentativa, o envio confere se ainda faz sentido: não envia para consulta cancelada, abortada ou já iniciada.
- Limite aceito: uma mensagem em espera segura as que estão atrás dela na mesma partição, por no máximo 5 minutos.
- Se nem a republicação funcionar, a leitura não é confirmada e o Kafka entrega de novo.
- O DLQ guarda a mensagem original, que contém os dados do evento; restrinja o acesso a ele como ao tópico principal.

## Dados guardados
Banco PostgreSQL próprio (`architect_hero_notification`), com changelogs do Liquibase em XML (`src/main/resources/db/changelog`). Datas e horários em `timestamptz`. Todo identificador criado pelo serviço é um **UUID v7 monotônico** (`UuidGenerator` do `commons`); uma regra de arquitetura proíbe `UUID.randomUUID()`.

| Tabela | O que guarda |
|---|---|
| `notification` | Uma linha por consulta: ID da consulta, data/hora, status da consulta, nome e e-mail do paciente, nome do beneficiário, nome do médico, nome, endereço e e-mail de contato da unidade, status da confirmação, quem abortou (`PACIENTE` ou `SCHEDULING`), `correlationId` e versão |
| `email_delivery` | Um e-mail de cada tipo (`CONFIRMACAO`, `LEMBRETE`, `CANCELAMENTO`) por notificação, com situação, tentativas, **tipo** do último erro e data de envio |
| `scheduling_response` | A resposta do paciente a comunicar ao Scheduling, com situação, tentativas, próxima tentativa e motivo da recusa |
| `processed_event` | Os `eventId` já processados (idempotência) |

**Não são guardados**: especialidade, telefone e resultados de exames. O evento os traz, mas nada os usa. Também não vão em e-mails, logs nem cabeçalhos do Kafka. Logs, exceções e motivos de erro não contêm e-mail, nome, endereço, resultados de exames nem token; o `correlationId` do evento aparece nas linhas de log escritas durante o seu tratamento.

## Variáveis de ambiente
Fora do perfil `local`, as variáveis **sem valor padrão** são obrigatórias: sem `NOTIFICATION_TOKEN_SECRET`, `NOTIFICATION_CALLBACK_SECRET`, `APP_PUBLIC_BASE_URL` e `SCHEDULING_BASE_URL`, o serviço não sobe.

| Variável | Uso | Padrão |
|---|---|---|
| `SERVER_PORT` | Porta HTTP | `8084` |
| `SPRING_DATASOURCE_URL`, `_USERNAME`, `_PASSWORD` | Banco próprio | `jdbc:postgresql://localhost:5433/architect_hero_notification`, `postgres`, vazio |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | Kafka | `localhost:9092` |
| `SPRING_MAIL_HOST`, `_PORT`, `_USERNAME`, `_PASSWORD` | Servidor SMTP (obrigatório para enviar e-mails) | host vazio, porta `587` |
| `NOTIFICATION_MAIL_FROM` | Remetente | `no-reply@architecthero.com.br` |
| `APP_PUBLIC_BASE_URL` | Endereço público usado nos links | **sem padrão** |
| `NOTIFICATION_TOKEN_SECRET` | Segredo do token do link | **sem padrão** |
| `SCHEDULING_BASE_URL` | Endereço do `scheduling-service` | **sem padrão** |
| `NOTIFICATION_CALLBACK_SECRET` | Chave enviada ao Scheduling (igual à dele) | **sem padrão** |
| `NOTIFICATION_SCHEDULING_MODE` | `REAL` chama o Scheduling; `SIMULATED` aceita tudo (só para desenvolvimento) | `REAL` (`SIMULATED` no perfil `local`) |
| `NOTIFICATION_RETRY_MAX_ATTEMPTS`, `_INITIAL_DELAY`, `_MULTIPLIER`, `_MAX_DELAY` | Política de retry | `8`, `30s`, `2.0`, `5m` |
| `NOTIFICATION_JOBS_ENABLED` | Liga os jobs agendados | `true` |
| `NOTIFICATION_REMINDERS_POLL_INTERVAL`, `_INITIAL_DELAY` | Job de lembretes | `PT1M`, `PT10S` |
| `NOTIFICATION_SCHEDULING_POLL_INTERVAL`, `_INITIAL_DELAY` | Job de respostas ao Scheduling | `PT10S`, `PT5S` |

## Como rodar

### Com o Docker Compose (da raiz do repositório)
```bash
docker compose up --build notification-service
```
Sobe também o `notification-postgres` (banco próprio, porta local `5433`), o Kafka e o **Mailpit**, que recebe os e-mails em vez de enviá-los: a caixa de entrada fica em <http://localhost:8025>. O serviço responde em <http://localhost:8084> (`/actuator/health`). Os padrões do compose servem ao desenvolvimento local; para usar um SMTP real, defina as variáveis `SPRING_MAIL_*` em um `.env` na raiz (o `.gitignore` já o ignora).

> No compose o Scheduling é chamado de verdade. Se o `scheduling-service` não estiver no ar, as respostas ficam pendentes e são repetidas, sem afetar o paciente.

### Localmente, com o perfil `local`
```bash
docker compose up -d notification-postgres kafka mailpit
mvn -pl notification-service -am -DskipTests install
mvn -pl notification-service spring-boot:run -Dspring-boot.run.profiles=local
```
O perfil `local` traz padrões de desenvolvimento (banco na porta `5433`, Mailpit em `localhost:1025`, segredos locais) e **simula o Scheduling**. Para chamar o real, defina `NOTIFICATION_SCHEDULING_MODE=REAL`.

### Experimentando sem o Event Producer
Enquanto o `event-producer-service` não publica eventos, publique um de exemplo no tópico (a chave é o `appointmentId`; ajuste `appointmentDateTime` para uma data futura, em horário de Brasília, sem fuso):
```bash
docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:29092 --topic architect-hero.scheduling.events \
  --property parse.key=true --property key.separator='|' <<'EOF'
6f1c2b9e-3a4d-4c8e-9b7a-0d5e1f2a3b4c|{"eventId":"0193b000-0000-7000-8000-000000000001","eventType":"APPOINTMENT_CREATED","aggregateType":"APPOINTMENT","aggregateId":"6f1c2b9e-3a4d-4c8e-9b7a-0d5e1f2a3b4c","operation":"CREATED","occurredAt":"2027-01-05T12:00:00Z","correlationId":"exemplo-1","schemaVersion":1,"payload":{"appointmentId":"6f1c2b9e-3a4d-4c8e-9b7a-0d5e1f2a3b4c","appointmentDateTime":"2027-02-10T10:30:00","status":"AGENDADO","doctorName":"Dra. Ana Souza","unitName":"Unidade Centro","unitContactEmail":"contato@unidade.exemplo","unitAddress":{"street":"Rua das Flores","number":"100","neighborhood":"Centro","city":"São Paulo","state":"SP","zipCode":"01001000"},"patientName":"Maria Paciente","patientEmail":"maria@exemplo.com","beneficiaryName":"Maria Paciente","operation":"CREATED"}}
EOF
```
O e-mail aparece no Mailpit; o link nele leva à página de resposta.

### Testes
```bash
mvn -pl notification-service -am test
```
Precisam do **Docker** em execução: os testes de integração usam Testcontainers com PostgreSQL, Kafka e Mailpit reais. Cobrem as regras de domínio, o fluxo do Kafka ao e-mail, o retry e o DLQ, a página e a resposta (inclusive cliques simultâneos), os lembretes com várias instâncias, o cancelamento, o cliente do Scheduling contra um servidor HTTP simulado, a privacidade dos logs e a arquitetura (`CleanArchitectureRules`).

## Extensão futura: SMS
O envio ao paciente passa por uma porta que não depende do canal:
```java
public interface NotificationSenderPort {
    void send(NotificationMessage message);
}
```
Hoje só existe a implementação por e-mail (`SmtpNotificationSender`). Para incluir o SMS:
1. Criar uma implementação da porta para SMS.
2. Guardar o telefone do paciente em `notification` (o evento já o traz) e fazer um changelog novo.
3. Incluir o canal em `email_delivery` e na sua restrição única.
4. Definir em quais casos usar cada canal, o que muda as regras de negócio.

A especialidade segue o mesmo caminho: o evento já a traz, e basta uma nova coluna se algum uso surgir.

## Estrutura de pacotes
Base: `br.com.architecthero.notification` (Clean Architecture, validada em todo build por `CleanArchitectureRules`).

| Camada | Pacote | Conteúdo |
|---|---|---|
| Domain | `domain.model`, `domain.enums`, `domain.policy`, `domain.repository`, `domain.exception` | Agregado `Notification`, `EmailDelivery`, `SchedulingResponse`, regra de relevância dos e-mails e portas dos repositórios |
| Application | `application.usecase`, `application.port`, `application.model` | Casos de uso (criados em `UseCaseConfig`, sem anotações do Spring) e portas (`NotificationSenderPort`, `SchedulingGatewayPort`, `ResponseTokenPort`) |
| Infrastructure | `messaging`, `persistence`, `mail`, `web`, `client`, `job`, `security`, `config` | Consumers e publicação de retry/DLQ, JPA, SMTP e templates, controller e página, cliente do Scheduling, jobs, token e configuração |

## Principais itens do `commons` utilizados
- `ConfirmationStatus` (`PENDENTE`, `CONFIRMADA`, `ABORTADA`), `AppointmentStatus`, `ClockProvider`, `TransactionRunnerPort`, `UuidGenerator`
- `KafkaTopics` (`SCHEDULING_EVENTS`, `NOTIFICATION_SCHEDULING_RETRY`, `NOTIFICATION_REMINDER_RETRY`, `NOTIFICATION_SCHEDULING_DLQ`, `NOTIFICATION_CONSUMER_GROUP`)
- `RetryHeaders`, `RetryPolicy`, `EventEnvelope`, `AppointmentEventPayload`
- `CleanArchitectureRules`
