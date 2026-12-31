# Tarefas 001: Notificações de agendamento

| | |
|---|---|
| Serviço | `notification-service` |
| Spec | `spec.md`, versão 13 |
| Plano | `plan.md`, versão 8 |

**Como usar:** faça uma tarefa por vez, na ordem. Cada etapa pode virar um Pull Request. Marque a tarefa só quando o "Pronto quando" for verdade.

## Etapa 1: Base

- [ ] **T01** Incluir Thymeleaf e Testcontainers para PostgreSQL no `pom.xml`, trocar o starter do Flyway pelo do Liquibase e tirar do README do serviço a promessa de SMS, que contradiz a spec. O empacotamento já está ativo na `development`.
  - **Pronto quando:** `mvn -pl notification-service -am package` termina sem erro, depois da T02.
- [ ] **T02** Criar o `application.yml`, o perfil `local` e o bean de `ClockProvider`. A classe principal já existe.
  - **Pronto quando:** todas as variáveis da seção 7 do plano são lidas e o serviço não sobe sem `NOTIFICATION_TOKEN_SECRET` fora do perfil `local`.
- [ ] **T03** Ajustar o `docker-compose.yml` da raiz conforme a seção 7 do plano: `notification-postgres` (D7), `mailpit` e as variáveis do Notification, sem alterar os outros serviços.
  - **Fazer antes da T04.** Na `development`, o compose liga o Notification ao banco do Scheduling; até esta tarefa, não subir o Notification pelo compose.
  - **Pronto quando:** `docker compose config` valida o arquivo, os outros serviços sobem como antes e, depois da T02, o Notification responde `/actuator/health` em `UP`.
- [ ] **T04** Criar os changelogs do Liquibase (XML) das quatro tabelas. (RNF06)
  - **Pronto quando:** um teste aplica os changelogs em um PostgreSQL vazio e confirma as restrições únicas, e o Hibernate valida o esquema.
- [ ] **T05** Criar o teste de arquitetura com `CleanArchitectureRules.checkAll`, mais a regra que proíbe `UUID.randomUUID()` no serviço. (RNF01, RNF07)
  - **Pronto quando:** o teste roda no build.

## Etapa 2: Domínio e persistência

- [ ] **T06** Criar `Notification` com as transições da seção 4 da spec. (RF13, RF14)
  - **Pronto quando:** testes unitários cobrem cada transição permitida e cada recusa.
- [ ] **T07** Criar `EmailDelivery` e `SchedulingResponse` com seus status. (RF26)
  - **Pronto quando:** testes unitários cobrem envio, falha, limite e descarte.
- [ ] **T08** Criar as portas dos repositórios, os adaptadores JPA e o adaptador do `TransactionRunnerPort` do `commons`. As chaves criadas depois por casos de uso vêm de `UuidGenerator`. (RNF07)
  - **Pronto quando:** testes com PostgreSQL salvam e leem cada agregado, e duas gravações simultâneas da mesma notificação geram conflito de versão.

## Etapa 3: E-mail de confirmação

- [ ] **T09** Criar `ProcessAppointmentEventUseCase` para criação e atualização simples. (RF03, RF04, RF06, RF09, RF19)
  - **Pronto quando:** CA01, CA02, CA09 e CA12 passam nas regras de criação dos registros, incluindo os casos de exatamente 24 horas e de 24 horas e 1 minuto. Os IDs da notificação e dos e-mails são UUID v7 crescentes, de `UuidGenerator`. (RNF07)
- [ ] **T10** Criar `ResponseTokenPort` com HMAC-SHA256. (RF11)
  - **Pronto quando:** o token é o mesmo para o mesmo ID, muda com outro segredo e um token alterado é recusado.
- [ ] **T11** Criar `NotificationSenderPort`, o adaptador SMTP e o template de confirmação. (RF07)
  - **Pronto quando:** o e-mail chega ao Mailpit com todos os dados da spec, sem a especialidade, e com nomes contendo HTML exibidos como texto.
- [ ] **T12** Criar `SendEmailUseCase` com reserva de envio. (RF25, RF26)
  - **Pronto quando:** dois envios simultâneos do mesmo registro geram um só e-mail, e uma reserva vencida pode ser retomada.
- [ ] **T13** Criar o consumer de agendamentos. (RF01, RNF04)
  - **Pronto quando:** CA01 e CA02 passam de ponta a ponta, do Kafka ao e-mail.

## Etapa 4: Retry e DLQ

- [ ] **T14** Configurar a `RetryPolicy` própria por propriedades. (RF23)
  - **Pronto quando:** um teste confere as sete esperas: 30 s, 1 min, 2 min, 4 min e três de 5 min.
- [ ] **T15** Criar o producer de retry e DLQ com `RetryHeaders`. (RF22, RF24)
  - **Pronto quando:** CA14 passa e nenhum cabeçalho contém dado pessoal.
- [ ] **T16** Criar o consumer de retry de agendamentos. (RF22, RF25)
  - **Pronto quando:** CA13 passa, e uma mensagem com o mesmo `eventId` retoma o envio em vez de ser descartada.

## Etapa 5: Resposta do paciente

- [ ] **T17** Ajustar `notification-api.yaml`: incluir o `GET` com `text/html` e a resposta `409` em `/confirm` e `/abort`. (RF12, RF14)
  - **Pronto quando:** o build gera as interfaces e o controller as implementa.
- [ ] **T18** Criar a página de resposta e `ViewNotificationUseCase`. (RF12, RF14)
  - **Pronto quando:** CA03 passa e a resposta traz os cabeçalhos `Cache-Control` e `Referrer-Policy` do plano.
- [ ] **T19** Criar `RespondNotificationUseCase` e os dois `POST`. (RF13, RF14)
  - **Pronto quando:** CA06, CA07 e CA17 passam, cada primeira resposta cria um registro em `scheduling_response`, com ID UUID v7 de `UuidGenerator` (RNF07), e uma resposta no exato horário da consulta é recusada.

## Etapa 6: Lembretes

- [ ] **T20** Criar `DispatchRemindersUseCase`, o job e o template de lembrete. (RF17, RF18, RF20)
  - **Pronto quando:** CA11 passa com duas execuções simultâneas, e o lembrete traz o link se `PENDENTE` ou o contato da unidade se `CONFIRMADA`.
- [ ] **T21** Criar o consumer de retry de lembretes. (RF22, RF25)
  - **Pronto quando:** um lembrete com falha é retentado e não é enviado se a consulta já começou.

## Etapa 7: Cancelamento

- [ ] **T22** Tratar cancelamento e encerramento em `ProcessAppointmentEventUseCase`. (RF02, RF05, RF08, RF10, RF21)
  - **Pronto quando:** CA10 e CA15 passam, com os dois formatos de cancelamento.
- [ ] **T23** Criar o e-mail de cancelamento. (RF27)
  - **Pronto quando:** CA08, CA19 e CA21 passam, cada exceção do RF27 tem um teste e um e-mail em `ENVIANDO` conta como enviado.

## Etapa 8: Comunicação com o Scheduling

- [ ] **T24** Criar `DeliverResponsesUseCase`, o job e a implementação simulada de `SchedulingGatewayPort`. (RF15, RF16)
  - **Pronto quando:** CA04, CA05, CA16, CA18 e CA20 passam com a implementação simulada.
- [ ] **T25** Criar o cliente REST real. (RF15, RF16)
  - O endpoint já existe na `development`; dá para testar de ponta a ponta com o Scheduling no compose.
  - **Pronto quando:** cada linha da tabela 5.6 do plano tem um teste com servidor simulado, a chave vai no header e não aparece em logs.

## Etapa 9: Fechamento

- [ ] **T26** Completar o README do serviço: SMS como extensão futura, dados guardados, variáveis e como rodar. A correção da promessa de SMS já sai na T01.
- [ ] **T27** Revisar a entrega contra a spec.
  - **Pronto quando:** os 21 critérios de aceite têm ao menos um teste, e os logs de uma execução completa não mostram dados pessoais nem tokens, e nenhum identificador criado pelo serviço vem de `UUID.randomUUID()` (a regra de arquitetura passa).

## Dependências de outras pessoas

| Quem | O quê | Afeta |
|---|---|---|
| Mayara | Implementar a publicação já combinada: JSON do envelope e `aggregateId` como chave | Uso real; os testes usam eventos de exemplo |
