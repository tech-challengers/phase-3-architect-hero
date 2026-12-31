# Plano 001: Notificações de agendamento

| | |
|---|---|
| Serviço | `notification-service` |
| Versão | 8 |
| Spec | `spec.md`, versão 13 |
| Status | Revisado em 30/12/2026; aprovado originalmente em 16/12/2026 |

Este plano descreve **como** atender a spec. Regras e critérios de aceite ficam só nela.

## 1. Visão geral

```mermaid
flowchart LR
    K1(("scheduling.events")) --> C["Consumer"]
    C --> DB[("PostgreSQL<br/>Notification")]
    C --> M["Envio de e-mail"]
    J1["Job de lembretes"] --> DB
    J1 --> M
    M --> SMTP["Servidor SMTP"]
    M -->|falha| R(("Tópicos de retry"))
    R --> RC["Consumers de retry"]
    RC --> M
    RC -->|limite atingido| D(("DLQ"))
    P["Paciente"] -->|abre link e responde| W["API e página"]
    W --> DB
    J2["Job de respostas"] --> DB
    J2 -->|REST| S["scheduling-service"]
```

Três ideias sustentam o desenho:

1. **Primeiro salvar, depois enviar.** Nenhum e-mail ou chamada REST sai antes de a intenção estar no banco. Uma queda nunca perde trabalho.
2. **E-mail falhou, vai para o Kafka.** Segue os tópicos de retry definidos pela equipe.
3. **Comunicação com o Scheduling falhou, fica no banco.** Não há tópico para isso; um job repete a chamada.

## 2. Pacotes

Base: `br.com.architecthero.notification`

| Camada | Pacote | Conteúdo |
|---|---|---|
| Domain | `domain.model` | `Notification` (agregado), `EmailDelivery`, `SchedulingResponse` |
| | `domain.enums` | `EmailType`, `EmailStatus`, `ResponseDeliveryStatus`, `AbortedBy` |
| | `domain.repository` | Portas dos três repositórios e de `ProcessedEvent` |
| Application | `application.usecase` | Casos de uso da seção 3 |
| | `application.port` | `NotificationSenderPort`, `SchedulingGatewayPort`, `ResponseTokenPort`. A transação usa o `TransactionRunnerPort` do `commons`. |
| Infrastructure | `infrastructure.messaging` | Consumers, producer de retry e DLQ, leitura do envelope |
| | `infrastructure.persistence` | Entidades JPA, repositórios e mapeadores |
| | `infrastructure.mail` | Envio SMTP e templates |
| | `infrastructure.web` | Controller, página e tratamento de erros |
| | `infrastructure.client` | Cliente REST do Scheduling |
| | `infrastructure.job` | Jobs agendados |
| | `infrastructure.config` | Beans, propriedades e relógio |

Os casos de uso não usam anotações do Spring; são criados em `UseCaseConfig`, como no `scheduling-service`.

## 3. Casos de uso

| Caso de uso | Acionado por | Requisitos |
|---|---|---|
| `ProcessAppointmentEventUseCase` | Consumers de agendamento | RF01 a RF10, RF19, RF21, RF27 |
| `SendEmailUseCase` | Consumers e job de lembretes | RF07, RF18, RF25, RF26 |
| `DispatchRemindersUseCase` | Job de lembretes | RF17, RF20 |
| `ViewNotificationUseCase` | `GET` da página | RF11, RF12, RF14 |
| `RespondNotificationUseCase` | `POST /confirm` e `/abort` | RF13 a RF15 |
| `DeliverResponsesUseCase` | Job de respostas | RF15, RF16 |

## 4. Banco de dados

Migrations com Liquibase, no mesmo formato do Scheduling: `db/changelog/db.changelog-master.xml` inclui um arquivo por tabela em `db/changelog/changes/NNN-*.xml`. As restrições de valores (`CHECK`) usam `<sql>`, porque o Liquibase não as cria por tags. Datas e horários em `timestamptz`.

**Identificadores (RNF07).** As chaves primárias `notification.id`, `email_delivery.id` e `scheduling_response.id` são UUID v7 criados no caso de uso com `UuidGenerator.generate()`, do `commons`; o banco não gera valores. A ordem crescente mantém os índices compactos. `processed_event.event_id` é o `eventId` do envelope e `appointment_id` vem do evento, então ambos entram como chegam. Um teste de arquitetura proíbe `UUID.randomUUID()` no serviço. Como o v7 revela o instante de criação, o `notificationId` do link não é segredo: quem protege o link é o token (seção 5.5).

### `notification`: uma linha por consulta

| Coluna | Observação |
|---|---|
| `id` | UUID, é o `notificationId` do link |
| `appointment_id` | UUID, único |
| `starts_at` | `appointmentDateTime` convertido com o fuso do `ClockProvider` |
| `appointment_status` | Último status recebido do Scheduling |
| `patient_name`, `patient_email`, `beneficiary_name` | |
| `doctor_name`, `unit_name`, `unit_address`, `unit_contact_email` | Endereço já formatado em texto |
| `confirmation_status` | `PENDENTE`, `CONFIRMADA`, `ABORTADA` |
| `aborted_by` | `PACIENTE` ou `SCHEDULING`; nulo se não abortada (RF27) |
| `responded_at` | Quando o paciente respondeu |
| `last_event_at` | `occurredAt` do último evento aplicado (RF04) |
| `correlation_id` | RNF04 |
| `version` | Controle de concorrência otimista |
| `created_at`, `updated_at` | |

O README do serviço cita também especialidade e telefone. Não serão guardados nesta versão, porque nada os usa (RNF03). A seção 5.7 mostra o que muda se o SMS entrar.

### `email_delivery`: um e-mail de cada tipo por notificação

| Coluna | Observação |
|---|---|
| `id`, `notification_id` | |
| `type` | `CONFIRMACAO`, `LEMBRETE`, `CANCELAMENTO` |
| `status` | Ver abaixo |
| `due_at` | Quando enviar; no lembrete, 24 horas antes |
| `attempts`, `last_error`, `sent_at` | RF26 |
| `lease_until` | Prazo da reserva de envio |
| `source_event_id` | Evento que originou o e-mail |

Restrição única em (`notification_id`, `type`).

`PENDENTE` → `ENVIANDO` → `ENVIADO`. Em falha temporária, `AGUARDANDO_RETRY`; no limite, `FALHOU`. Se deixou de fazer sentido, `DESCARTADO`.

### `scheduling_response`: resposta a comunicar ao Scheduling

`id`, `notification_id` (único), `response` (`CONFIRMADO` ou `CANCELADO`), `status` (`PENDENTE`, `ENTREGUE`, `RECUSADA`, `EXPIRADA`), `attempts`, `next_attempt_at`, `lease_until`, `last_error`, `delivered_at`.

### `processed_event`: idempotência

`event_id` (chave primária), `appointment_id`, `processed_at`.

## 5. Fluxos

### 5.1 Evento de agendamento

1. Ler a mensagem como texto e converter para `EventEnvelope<AppointmentEventPayload>`. Se for inválida, enviar ao DLQ e confirmar a leitura (RF24).
2. Em uma única transação:
   - registrar o `eventId`; se já existir, ir direto ao passo 3;
   - se `occurredAt` for anterior a `last_event_at`, não alterar nada;
   - criar ou atualizar a notificação;
   - criar ou descartar os e-mails conforme a tabela abaixo.
3. Enviar os e-mails `PENDENTE` ou `AGUARDANDO_RETRY` originados por esse evento, exceto lembretes.
4. Se um envio falhar, publicar a mensagem original no tópico de retry.
5. Confirmar a leitura no Kafka só depois disso.

O passo 2 vai ao passo 3 em vez de encerrar porque uma mensagem de retry traz o mesmo `eventId`. Sem isso, a retentativa seria descartada como duplicada.

| Evento | Notificação | E-mails |
|---|---|---|
| Criação, consulta futura | Cria como `PENDENTE` | Cria `CONFIRMACAO`. Cria `LEMBRETE` com `due_at = starts_at - 24h` só se `starts_at - agora > 24h` (RF19) |
| Criação, consulta passada | Cria como `PENDENTE` | Nenhum |
| Cancelamento | `ABORTADA`, por `SCHEDULING` se ainda não estava | Ver regras abaixo |
| Cancelamento de consulta desconhecida | Cria já `ABORTADA` | Nenhum (RF05) |
| `CONCLUIDO` ou `NAO_COMPARECEU` | Atualiza `appointment_status` | Descarta os não enviados |
| Outra atualização | Atualiza `appointment_status` | Nenhum |

**Regras do cancelamento (RF27)**, na mesma transação do passo 2:

1. Se a notificação já estava `ABORTADA` com `aborted_by = PACIENTE`, mantém assim; senão, marca `ABORTADA` com `aborted_by = SCHEDULING`.
2. Descarta os e-mails em `PENDENTE` ou `AGUARDANDO_RETRY`, com `DESCARTADO`.
3. Cria `CANCELAMENTO` só se as três condições forem verdadeiras:
   - `aborted_by` é `SCHEDULING`;
   - a consulta não foi iniciada (`agora < starts_at`);
   - existe `email_delivery` de `CONFIRMACAO` ou `LEMBRETE` com status `ENVIADO` ou `ENVIANDO`.

`ENVIANDO` conta porque o e-mail pode já ter saído pelo SMTP. Se o envio em andamento falhar depois, o paciente recebe só o aviso de cancelamento, o que é aceitável.

**Relógio:** "agora" é sempre `ClockProvider.now()`. O RF25, no envio, e o RF14, no `GET` e no `POST`, usam a mesma comparação `agora >= starts_at` para "consulta iniciada". No `POST`, a verificação ocorre dentro da transação que grava a resposta.

### 5.2 Envio de um e-mail

1. Reservar a linha: passar para `ENVIANDO` com `lease_until` de 2 minutos, em um `UPDATE` condicional. Só uma instância consegue.
2. Conferir se ainda faz sentido (RF25). Se não, marcar `DESCARTADO`.
3. Enviar por SMTP, fora de transação e com timeout de 10 segundos.
4. Marcar `ENVIADO`, ou registrar o erro e marcar `AGUARDANDO_RETRY`.

Se o serviço cair durante o envio, a reserva vence e o e-mail pode ser retomado. É daí que vem o risco raro de e-mail repetido, já aceito na spec.

### 5.3 Lembretes

Um job roda a cada minuto. Ele busca lembretes `PENDENTE` com `due_at` vencido, ou `ENVIANDO` com reserva vencida, usando `FOR UPDATE SKIP LOCKED` para dividir o trabalho entre instâncias (RNF02). Em falha, publica o ID do e-mail em `NOTIFICATION_REMINDER_RETRY`.

### 5.4 Retry e DLQ

- A política é `new RetryPolicy(8, Duration.ofSeconds(30), 2.0, Duration.ofMinutes(5))`, com valores vindos de propriedades.
- A mensagem leva tentativa, limite, tópico original, motivo do erro, próximo horário e `correlationId` em `RetryHeaders`. O motivo é o tipo do erro, sem dados pessoais.
- O consumer de retry lê `NEXT_RETRY_AT`. Se ainda for cedo, usa `nack` com espera de no máximo 30 segundos e verifica de novo.
- Quando `shouldRetry` for falso, publica em `NOTIFICATION_SCHEDULING_DLQ` e marca o e-mail como `FALHOU`.
- Se nem a publicação no retry funcionar, a leitura não é confirmada e o Kafka entrega de novo.

**Limitação aceita:** uma mensagem em espera segura as que estão atrás dela na mesma partição. O atraso é de no máximo 5 minutos por espera.

### 5.5 Resposta do paciente

1. O link é `{APP_PUBLIC_BASE_URL}/api/v1/notifications/{notificationId}?token={token}`.
2. O `GET` valida o token e devolve a página. Não altera nada.
3. Os botões chamam os `POST` existentes com `fetch`, e a página mostra o resultado.
4. O `POST` valida token e regras, muda o status e cria a linha em `scheduling_response`, tudo na mesma transação.
5. Dois cliques simultâneos são resolvidos pela coluna `version`: o segundo relê o estado e recebe sucesso (mesma resposta) ou `409`.

**Token:** HMAC-SHA256 do `notificationId` com um segredo do serviço. É impossível de deduzir sem o segredo, não precisa ser guardado e é igual no e-mail de confirmação e no lembrete. A comparação é feita em tempo constante. Trocar o segredo invalida os links já enviados.

**Página:** responde com `Cache-Control: no-store` e `Referrer-Policy: no-referrer`, para o token não vazar.

### 5.6 Comunicação com o Scheduling

Um job roda a cada 10 segundos, reserva as respostas pendentes e chama `POST /api/v1/appointments/{appointmentId}/confirmation`, com o header `X-Notification-Service-Key`. O segredo nunca aparece em logs.

| Resultado | Ação |
|---|---|
| `200` | `ENTREGUE` |
| `404`, `422` | `RECUSADA`, com o motivo (RF16) |
| `400` | `RECUSADA`, com log de erro, pois indica erro no Notification |
| `403` | Nova tentativa, com log de erro de configuração |
| `5xx` ou sem resposta | Nova tentativa, com espera crescente de 30 s até 5 min |
| Consulta iniciada (`agora >= starts_at`) antes da entrega | `EXPIRADA`, com log de erro (RF15) |

O endpoint já existe na `development`. A implementação simulada de `SchedulingGatewayPort` fica só para testes e para o perfil `local`.

### 5.7 Extensão futura: SMS

O envio passa por uma porta que não depende do canal:

```java
public interface NotificationSenderPort {
    void send(NotificationMessage message);
}
```

Nesta versão só existe a implementação por e-mail. A porta e o README deixam explícito que SMS está previsto, mas não implementado. Para incluí-lo:

1. Criar uma implementação da porta para SMS.
2. Guardar `patient_phone` em `notification`. O evento já traz o dado.
3. Incluir o canal em `email_delivery` e na sua restrição única.
4. Definir em quais casos usar cada canal, o que exige mudar a spec.

A especialidade segue o mesmo caminho: o evento já a traz, e basta uma nova coluna se algum uso surgir.

## 6. Dependências a incluir no `pom.xml`

| Dependência | Motivo |
|---|---|
| Starter Thymeleaf | Templates dos e-mails e da página, com escape automático dos nomes |
| Testcontainers para PostgreSQL (teste) | Validar `SKIP LOCKED`, restrições e changelogs no banco real |

O starter do Flyway e o driver dele saem do `pom.xml` e entram o starter do Liquibase, como no Scheduling. O restante já está no módulo. Na `development`, a classe principal, o empacotamento e o Dockerfile já existem.

## 7. Configuração

Os nomes seguem o `docker-compose.yml` da `development`, que usa os nomes padrão do Spring.

| Variável | Uso |
|---|---|
| `SERVER_PORT` | `8084`, já definida no compose |
| `SPRING_DATASOURCE_URL`, `_USERNAME`, `_PASSWORD` | Banco próprio (D7) |
| `SPRING_KAFKA_BOOTSTRAP_SERVERS` | Kafka; `kafka:29092` dentro do compose |
| `SPRING_MAIL_HOST`, `_PORT`, `_USERNAME`, `_PASSWORD` | E-mail |
| `NOTIFICATION_MAIL_FROM` | Remetente |
| `APP_PUBLIC_BASE_URL` | Endereço usado nos links |
| `NOTIFICATION_TOKEN_SECRET` | Segredo do HMAC, sem valor padrão fora do perfil `local` |
| `SCHEDULING_BASE_URL` | `http://scheduling-service:8082` dentro do compose |
| `NOTIFICATION_CALLBACK_SECRET` | Chave enviada ao Scheduling; mesmo valor configurado nele |

### Mudanças no `docker-compose.yml` (T03)

Só o bloco do Notification muda; os outros serviços continuam iguais.

| Item | Especificação |
|---|---|
| `notification-postgres` | Novo serviço `postgres:17-alpine`, banco `architect_hero_notification`, porta local `5433`, volume próprio `notification-postgres-data` e healthcheck com `pg_isready` |
| `mailpit` | Novo serviço `axllent/mailpit`, portas `8025` (caixa de e-mails no navegador) e `1025` (SMTP) |
| `notification-service` | Datasource aponta para `notification-postgres`; depende dele (saudável), do Kafka e do Mailpit |
| Variáveis | As da tabela acima. Padrões locais: SMTP `mailpit:1025` sem usuário, links em `http://localhost:8084`, Scheduling em `http://scheduling-service:8082` e `NOTIFICATION_CALLBACK_SECRET` igual ao padrão já usado pelo Scheduling |

Para usar um SMTP real, basta definir as variáveis `SPRING_MAIL_*` em um `.env` na raiz, que o `.gitignore` já ignora.

**Por que um container separado:** criar um segundo banco no PostgreSQL existente exigiria um script de inicialização, e ele só roda em volume vazio. Quem já tem o volume local precisaria apagá-lo e perderia os dados do Auth e do Scheduling.

## 8. Testes

| Nível | O que cobre | Critérios |
|---|---|---|
| Unitário de domínio | Transições de status e regras de recusa | CA04 a CA07, CA17 |
| Unitário de casos de uso | Regras por evento e job de entrega ao Scheduling, com relógio fixo avançado no teste, incluindo o limite exato de 24 horas e o início da consulta | CA01, CA08 a CA10, CA12, CA14, CA15, CA19, CA20, CA21 |
| Integração com PostgreSQL | Changelogs, idempotência, reserva, concorrência e ordem dos UUID v7 nas chaves | CA02, CA11 |
| Integração com Kafka embarcado | Retry, DLQ e evento inválido sem travar a fila | CA02, CA13, CA14 |
| Web | Página, `200`, `404`, `409` e `GET` sem efeito | CA03, CA06, CA08, CA17 |
| Cliente REST | Cada resposta da tabela 5.6, com servidor simulado e relógio fixo | CA16, CA18, CA20 |
| Arquitetura | `CleanArchitectureRules.checkAll` | RNF01 |

## 9. Riscos

| Risco | Efeito | Tratamento |
|---|---|---|
| Compose da `development` liga o Notification ao banco do Scheduling | Changelogs do Liquibase aplicados no banco errado | Fazer a T03 antes de subir o Notification no compose ou rodar a T04 nele |
| Event Producer ainda não implementado | Sem eventos reais | Publicar mensagens de exemplo no Kafka local, no formato do `EventEnvelope` |
| Remarcação gera dois eventos de consultas diferentes | O e-mail da nova consulta pode chegar antes do cancelamento da antiga | Aceito: os dois e-mails são independentes e corretos em qualquer ordem |
| Segredo diferente nos dois serviços | Respostas ficam presas em `403` | Log de erro claro e o mesmo valor no compose para os dois |
| Endpoint do Scheduling publicado no API Gateway | Exposição de uma operação que cancela consultas, protegida só pelo segredo | Não publicar no Gateway |

## 10. Ordem de implementação

1. Base: classe principal, configuração, changelogs do Liquibase e teste de arquitetura.
2. Domínio e persistência.
3. Consumer, idempotência e e-mail de confirmação.
4. Retry e DLQ.
5. Página e resposta do paciente (T17 a T19).
6. Lembretes.
7. Cancelamento e e-mail de aviso.
8. Comunicação com o Scheduling (T24 e T25).

Cada etapa termina com os testes dos seus critérios passando e pode virar um Pull Request próprio.
