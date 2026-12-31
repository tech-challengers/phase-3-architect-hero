# Spec 001: Notificações de agendamento

| | |
|---|---|
| Serviço | `notification-service` |
| Responsável | Fabricio Moreira Pedroso |
| Versão | 13, com a revisão de 30/12/2026 |
| Status | Fechada; pendências externas na seção 9 |
| Origem | Documentação de Arquitetura Técnica e branch `development` |

**Como ler:** itens marcados com **[Dn]** dependem de uma decisão da seção 9.

## 1. Objetivo

Avisar o paciente por e-mail sobre sua consulta, permitir que ele confirme ou aborte a presença por um link e lembrá-lo 24 horas antes do atendimento.

## 2. Escopo

**Incluído**

- Consumir os eventos de agendamento.
- Enviar e-mail com link para confirmar ou abortar.
- Registrar o status da confirmação.
- Enviar lembrete 24 horas antes.
- Avisar por e-mail quando a consulta for cancelada.
- Tratar falhas, retentativas e eventos duplicados ou fora de ordem.
- Informar a resposta do paciente ao Scheduling Service, por REST.

**Fora do escopo**

- SMS. O README do serviço cita suporte, mas a documentação de arquitetura o exclui desta versão.
- Criar ou remarcar agendamentos.
- Cadastro e autenticação de usuários.
- Frontend. A única página é a de resposta do paciente, mínima e servida pelo próprio serviço.

## 3. Histórias

| ID | Prioridade | História |
|---|---|---|
| H1 | P1 | Como paciente, quero receber um e-mail quando minha consulta for agendada, para conferir os dados. |
| H2 | P1 | Como paciente, quero confirmar ou abortar a consulta por um link, sem precisar de login. |
| H3 | P2 | Como paciente, quero receber um lembrete 24 horas antes, para não esquecer a consulta. |
| H4 | P2 | Como paciente, quero ser avisado se a consulta for cancelada ou remarcada, para não usar a data antiga. |
| H5 | P1 | Como equipe, queremos que falhas sejam retentadas e rastreáveis, para nenhuma notificação se perder em silêncio. |

## 4. Status

O serviço guarda duas informações separadas:

- **Situação do envio:** se cada e-mail foi enviado, está pendente ou falhou (RF26).
- **Status da confirmação:** a resposta do paciente, descrita abaixo.

O Scheduling continua sendo o dono da consulta. O Notification registra a resposta e a repassa; não decide se a consulta será confirmada ou cancelada. Ele guarda a resposta para recusar um abortamento após a confirmação, não repetir a comunicação e não enviar lembrete de consulta abortada.

| De | Para | Quando |
|---|---|---|
| (nova) | `PENDENTE` | A consulta é agendada |
| `PENDENTE` | `CONFIRMADA` | O paciente confirma |
| `PENDENTE` | `ABORTADA` | O paciente aborta |
| `PENDENTE` ou `CONFIRMADA` | `ABORTADA` | A consulta é cancelada no Scheduling |

- Para o paciente, a resposta é definitiva: depois de confirmar, ele não aborta pelo link; depois de abortar, não confirma.
- Há uma notificação por consulta. Remarcar cancela a consulta original e cria outra, com novo ID. Assim, a notificação original vira `ABORTADA` e a nova consulta ganha a sua própria, `PENDENTE`.
- Se o paciente não responder até o horário, o status continua `PENDENTE` e o link deixa de funcionar.

## 5. Requisitos funcionais

**Consulta iniciada:** em toda a spec, a consulta está iniciada quando o horário atual, dado pelo `ClockProvider` em `America/Sao_Paulo`, é igual ou posterior a `appointmentDateTime`.

### Eventos

- **RF01** Consumir `KafkaTopics.SCHEDULING_EVENTS` com o grupo `KafkaTopics.NOTIFICATION_CONSUMER_GROUP`.
- **RF02** Detectar cancelamento tanto por `APPOINTMENT_DELETED` quanto por `APPOINTMENT_UPDATED` com status `CANCELADO`. O Scheduling pode emitir os dois.
- **RF03** Processar cada `eventId` uma única vez.
- **RF04** Descartar eventos com `occurredAt` anterior ao último aplicado para a mesma consulta.
- **RF05** Se um cancelamento chegar antes da criação, a criação atrasada não gera e-mail.

### E-mail de confirmação

- **RF06** Enviar o e-mail quando uma consulta futura for agendada.
- **RF07** O e-mail contém nome do paciente, data, horário, médico, unidade com endereço e o link. Se `beneficiaryName` for diferente de `patientName`, informar também para quem é a consulta.
- **RF08** A remarcação não exige regra própria: chega como o cancelamento da consulta original (RF02) e a criação de outra, com novo ID (RF06). Como são consultas diferentes, os dois eventos podem chegar em qualquer ordem, e ambas as ordens devem funcionar.
- **RF09** Atualizações que não sejam cancelamento não geram e-mail. Isso inclui o registro de exames e a mudança de status para `CONFIRMADO`.
- **RF10** Consultas com status `CONCLUIDO` ou `NAO_COMPARECEU` não recebem mais e-mails, e seus links são recusados.

### Link de resposta

- **RF11** O link funciona sem login e usa o `notificationId` e um token impossível de deduzir.
- **RF12** Abrir o link apenas mostra os dados e os botões Confirmar e Abortar. A resposta só é registrada ao acionar um botão, porque filtros de e-mail costumam abrir links automaticamente.
- **RF13** Repetir a mesma resposta mostra sucesso e não gera novo efeito.
- **RF14** São recusados, com mensagem clara:
  - token inválido;
  - consulta cancelada (inclusive por remarcação), encerrada ou já iniciada;
  - tentativa de confirmar uma consulta `ABORTADA`;
  - tentativa de abortar uma consulta `CONFIRMADA`. A página orienta o paciente a falar com a unidade e mostra o e-mail de contato.
- **RF15** Confirmações e abortamentos são comunicados ao Scheduling Service por REST. A resposta do paciente é salva antes da chamada e, se o Scheduling falhar ou estiver indisponível, a comunicação é repetida até ser aceita. O paciente não espera por ela. Se a consulta for iniciada antes de a comunicação ser aceita, a resposta é registrada como expirada, deixa de ser enviada e o caso é registrado em log como erro.
- **RF16** Se o Scheduling recusar a resposta em definitivo, por exemplo porque a consulta já foi cancelada, não repetir a chamada e registrar a resposta como recusada, com o motivo.

### Lembrete

- **RF17** Enviar um lembrete 24 horas antes da consulta, com status `PENDENTE` ou `CONFIRMADA`.
- **RF18** O lembrete inclui um link válido para responder se o status for `PENDENTE`. Se for `CONFIRMADA`, inclui o contato da unidade.
- **RF19** Programar o lembrete só se faltarem mais de 24 horas quando o agendamento for processado. Com 24 horas ou menos, o e-mail de confirmação basta; assim o paciente não recebe os dois e-mails ao mesmo tempo.
- **RF20** Se o serviço estiver fora do ar na hora prevista, enviar o lembrete ao voltar, desde que a consulta ainda não tenha começado.
- **RF21** Cancelamento ou abortamento remove o lembrete.

### E-mail de cancelamento

- **RF27** Enviar um e-mail quando a consulta for cancelada no Scheduling, com a data, o horário e o médico da consulta cancelada. Não enviar se:
  - o próprio paciente abortou pelo link;
  - a consulta já foi iniciada;
  - nenhum e-mail de confirmação ou lembrete dessa consulta foi enviado.

  Um e-mail que estava sendo enviado no momento do cancelamento conta como enviado: na dúvida, o paciente recebe o aviso.

### Falhas

- **RF22** Falhas temporárias vão para o tópico de retry correspondente, com os cabeçalhos de `RetryHeaders`:
  - eventos de agendamento: `KafkaTopics.NOTIFICATION_SCHEDULING_RETRY`
  - lembretes: `KafkaTopics.NOTIFICATION_REMINDER_RETRY`
- **RF23** Usar uma `RetryPolicy` própria: 8 tentativas, espera inicial de 30 s, multiplicador 2 e máximo de 5 min, cobrindo cerca de 20 minutos de queda. Após o limite, encaminhar para `KafkaTopics.NOTIFICATION_SCHEDULING_DLQ`. O `commons` não tem um DLQ separado para lembretes.
- **RF24** Eventos inválidos, como os sem e-mail do paciente, vão direto ao DLQ, sem retentativa.
- **RF25** Antes de cada retentativa, verificar se a notificação ainda faz sentido. Não enviar para consulta cancelada ou já iniciada.
- **RF26** Registrar, para cada e-mail, tipo, situação, número de tentativas, último erro e data de envio.

## 6. Critérios de aceite

| ID | Dado | Quando | Então | Cobre |
|---|---|---|---|---|
| CA01 | uma consulta futura | chega `APPOINTMENT_CREATED` | o paciente recebe um e-mail e o status fica `PENDENTE` | RF06, RF07 |
| CA02 | um evento já processado | o mesmo `eventId` chega de novo | nenhum novo e-mail é gerado | RF03 |
| CA03 | status `PENDENTE` | o link é aberto, sem acionar botão | o status continua `PENDENTE` | RF12 |
| CA04 | status `PENDENTE` | o paciente confirma | o status vira `CONFIRMADA` e o Scheduling é informado | RF15 |
| CA05 | status `PENDENTE` | o paciente aborta | o status vira `ABORTADA`, o Scheduling é informado e o lembrete é removido | RF15, RF21 |
| CA06 | status `CONFIRMADA` | o paciente confirma outra vez | ele vê sucesso e o Scheduling não é informado de novo | RF13 |
| CA07 | status `ABORTADA` | o paciente tenta confirmar | a resposta é recusada | RF14 |
| CA08 | uma consulta `CONFIRMADA` | ela é remarcada | a notificação original vira `ABORTADA`, seu link é recusado e o paciente recebe dois e-mails: o cancelamento da original e a confirmação da nova, com status `PENDENTE` | RF08, RF14, RF27 |
| CA09 | uma consulta confirmada | chega a atualização de status `CONFIRMADO` ou de exames | nenhum e-mail é enviado | RF09 |
| CA10 | um lembrete programado | chega `APPOINTMENT_UPDATED` com status `CANCELADO` | o lembrete não é enviado e o status vira `ABORTADA` | RF02, RF21 |
| CA11 | uma consulta marcada para daqui a 3 dias | faltam 24 horas | exatamente um lembrete é gerado, mesmo com duas instâncias do serviço | RF17, RNF02 |
| CA12 | uma consulta marcada para daqui a 10 horas, ou para daqui a exatamente 24 horas | o evento é processado | só o e-mail de confirmação é enviado; com 24 horas e 1 minuto, o lembrete também é programado | RF19 |
| CA13 | o servidor de e-mail fora do ar | um envio falha | há retentativa e, esgotado o limite, a mensagem vai ao DLQ | RF22, RF23 |
| CA14 | um evento sem e-mail do paciente | ele é processado | vai ao DLQ e os próximos eventos seguem normalmente | RF24 |
| CA15 | um cancelamento já aplicado | chega um evento mais antigo da mesma consulta | o status continua `ABORTADA` e nenhum e-mail é enviado | RF04, RF05 |
| CA16 | o Scheduling indisponível | o paciente responde | ele vê sucesso e a comunicação é entregue depois | RF15 |
| CA17 | status `CONFIRMADA` | o paciente tenta abortar | a resposta é recusada, o status não muda e a página mostra o contato da unidade | RF14 |
| CA18 | uma resposta salva, ainda não comunicada | o Scheduling a recusa porque a consulta já foi cancelada | a resposta fica registrada como recusada, com o motivo, e a chamada não é repetida | RF16 |
| CA19 | status `ABORTADA` pelo paciente | chega o cancelamento vindo do Scheduling | nenhum e-mail é enviado | RF27 |
| CA20 | uma resposta salva, ainda não comunicada, com o Scheduling fora do ar | a consulta é iniciada | a resposta fica registrada como expirada, deixa de ser enviada e um erro é registrado em log | RF15 |
| CA21 | uma consulta cujo e-mail de confirmação ainda aguarda retry | ela é cancelada | o e-mail de confirmação é descartado e nenhum e-mail de cancelamento é enviado | RF27 |

## 7. Requisitos não funcionais

- **RNF01 Arquitetura:** respeitar as camadas Domain, Application e Infrastructure, validadas com `CleanArchitectureRules.checkAll`, e reutilizar os contratos do `commons`.
- **RNF02 Concorrência:** mais de uma instância pode rodar sem duplicar lembretes.
- **RNF03 Privacidade:** não registrar e-mail, nome, telefone ou token em logs. O payload traz resultados de exames: eles não devem ser persistidos, registrados nem enviados. Não incluir a especialidade no e-mail.
- **RNF04 Rastreabilidade:** propagar o `correlationId` do evento em logs e mensagens publicadas.
- **RNF05 Fuso horário:** `appointmentDateTime` vem sem fuso. Interpretar em `America/Sao_Paulo`, pelo `ClockProvider`, como faz o Scheduling.
- **RNF06 Persistência:** usar banco PostgreSQL próprio com Liquibase, com os changelogs em XML como no Scheduling, sem acessar o banco de outros serviços.
- **RNF07 Identificadores:** todo identificador criado pelo serviço (notificação, e-mail e resposta ao Scheduling) é um UUID versão 7, monotônico, gerado por `UuidGenerator` do `commons`. Não usar `UUID.randomUUID()`, porque o UUID aleatório fragmenta os índices das chaves primárias. O `eventId` e o `appointmentId` vêm dos outros serviços e são usados como chegam. Como o UUID v7 revela o instante de criação, a segurança do link de resposta vem do token (RF11), nunca do `notificationId`.

**Limite conhecido:** SMTP não permite garantir envio exatamente único. Se o serviço cair logo após o envio e antes de registrá-lo, o e-mail pode sair duas vezes. A spec aceita esse caso raro em troca de não perder notificações.

## 8. Contratos conferidos no repositório

### Evento de entrada

`AppointmentEventPayload` já traz todos os dados necessários, e o Scheduling os preenche em criação, atualização e cancelamento.

| Dado | Campo |
|---|---|
| ID da consulta | `appointmentId` |
| Paciente | `patientName`, `patientEmail`, `beneficiaryName` |
| Data e horário | `appointmentDateTime` |
| Status | `status` |
| Médico | `doctorName` |
| Unidade | `unitName`, `unitAddress`, `unitContactEmail` |

### API REST do Notification

`notification-api.yaml` já define `POST /api/v1/notifications/{notificationId}/confirm` e `.../abort`, com `token` na query. O contrato será ajustado pela tarefa T17:

| Chamada | Uso | Resultado |
|---|---|---|
| `GET /api/v1/notifications/{notificationId}?token=...` | Link do e-mail | Página HTML com os dados e os botões. Não altera nada. |
| `POST .../confirm` e `POST .../abort` | Botões da página | JSON, como já definido. A própria página mostra o resultado ao paciente. |

Os `POST` passam a responder `409` quando a resposta não for mais permitida (RF14). Token inválido responde `404`.

### Chamada ao Scheduling

Endpoint já implementado pelo Caio na `development`:

`POST /api/v1/appointments/{appointmentId}/confirmation`

- **Header:** `X-Notification-Service-Key`, com o segredo `NOTIFICATION_CALLBACK_SECRET`, o mesmo nos dois serviços.
- **Corpo:** `{ "status": "CONFIRMADO" }` ou `{ "status": "CANCELADO" }`.
- **Remarcação:** usar sempre o `appointmentId` da notificação. Uma consulta remarcada tem outro ID e outra notificação.

| Resposta | Significado | O que o Notification faz |
|---|---|---|
| `200` | Aplicada, ou a consulta já estava nesse status | Marca como comunicada |
| `404` ou `422` | Consulta inexistente, ou a mudança não é mais possível, por exemplo porque já foi cancelada ou concluída | Registra o motivo e não repete |
| `400` | Corpo inválido: erro do Notification | Registra erro e não repete |
| `403` | Segredo ausente ou diferente | Registra erro e repete; é configuração, não falha do paciente |
| `5xx` ou sem resposta | Falha temporária | Repete |

Repetir a mesma chamada é seguro: o Scheduling devolve `200` se a consulta já estiver no status pedido.

A chave volta a ser usada porque o Caio a implementou e o endpoint a exige. Mesmo assim, o endpoint não deve ser publicado no API Gateway.

## 9. Decisões

### Pendentes

Nenhuma.

### Tomadas

| ID | Decisão | Com quem |
|---|---|---|
| D1 | A comunicação com o Scheduling é por REST, com o endpoint da seção 8 e a chave `X-Notification-Service-Key`. Eventos foram descartados para manter o fluxo simples. | Caio |
| D3 | O Event Producer publica o JSON do envelope gravado na Outbox, com `aggregateId` como chave. Os eventos de uma consulta chegam em ordem, mas a entrega é "pelo menos uma vez": RF03 e RF04 continuam necessários. | Mayara |
| D4 | Remarcar cancela a consulta original e cria uma nova, com novo ID e status `AGENDADO`, na mesma transação. Já implementado na `development`. | Caio |
| D5 | O paciente recebe e-mail quando a consulta é cancelada, com as exceções do RF27. | Fabricio |
| D7 | O Notification tem um PostgreSQL próprio no compose, `notification-postgres`, com o banco `architect_hero_notification` e porta local `5433`. Um container separado evita mexer no banco e nos volumes dos outros serviços. | Fabricio |

## 10. Tarefas

Ver `tasks.md`.

## 11. Situação

A spec está fechada. A única pendência externa para uso real é a publicação dos eventos pelo Event Producer, que na `development` ainda tem apenas a classe principal.
