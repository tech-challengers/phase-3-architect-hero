# Validação 001: Notificações de agendamento

| | |
|---|---|
| Serviço | `notification-service` |
| Spec | `spec.md`, versão 12 |
| Branch | `feature/notification-service` |

A validação tem duas partes:

1. **Testes automáticos:** cobrem os 21 critérios de aceite, inclusive os difíceis de reproduzir à mão, como concorrência e relógio.
2. **Fluxo manual de ponta a ponta:** prova que o Notification funciona com o Scheduling real, o Kafka e o Mailpit, usando o payload que o Scheduling de fato grava.

O Event Producer ainda não está implementado, então os eventos não chegam ao Kafka sozinhos. Na parte 2, um script faz o papel dele: lê a tabela `outbox_events` do Scheduling e publica no Kafka, com o `aggregateId` como chave, como foi combinado com a Mayara.

**Pré-requisitos:** Docker em execução, JDK 25, Maven, `curl` e Python 3.

## Parte 1: Testes automáticos

Na raiz do repositório:

```bash
mvn -pl notification-service -am verify
```

- [ ] Todos os testes passam.
- [ ] O teste de arquitetura (`NotificationArchitectureTest`) passa.

Se algum teste de integração falhar ao iniciar, confira se o Docker está rodando, porque o Testcontainers depende dele.

## Parte 2: Fluxo de ponta a ponta

### 2.1 Subir o ambiente

```bash
docker compose up --build -d postgres kafka scheduling-service notification-postgres mailpit notification-service
docker compose ps
curl -s localhost:8082/actuator/health
curl -s localhost:8084/actuator/health
```

- [ ] Os dois `health` respondem `UP`.
- [ ] O Mailpit abre em <http://localhost:8025>.

Atalho usado nas consultas ao banco do Notification:

```bash
alias npsql='docker compose exec -T notification-postgres psql -U postgres -d architect_hero_notification -c'
```

### 2.2 Gerar tokens para o Scheduling

No compose, o Scheduling exige JWT, e o Auth Service ainda não emite tokens. Este script gera tokens assinados com o `JWT_SECRET` padrão do compose. Salve como `gerar-token.py`:

```python
import base64, hashlib, hmac, json, sys, time, uuid

SECRET = b"architect-hero-local-jwt-secret-key-at-least-32-bytes"

def b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()

role, name, email = sys.argv[1], sys.argv[2], sys.argv[3]
uid = sys.argv[4] if len(sys.argv) > 4 else str(uuid.uuid4())
now = int(time.time())
header = {"alg": "HS256", "typ": "JWT"}
claims = {"sub": uid, "uid": uid, "name": name, "email": email,
          "role": role, "token_type": "ACCESS", "iat": now, "exp": now + 86400}
signing_input = f"{b64(json.dumps(header).encode())}.{b64(json.dumps(claims).encode())}"
signature = hmac.new(SECRET, signing_input.encode(), hashlib.sha256).digest()
print(f"{signing_input}.{b64(signature)}")
```

```bash
PACIENTE_ID=$(python3 -c "import uuid; print(uuid.uuid4())")
ENF=$(python3 gerar-token.py ENFERMEIRA "Enfermeira Teste" enf@teste.local)
PAC=$(python3 gerar-token.py PACIENTE "Maria Paciente" maria@teste.local $PACIENTE_ID)
```

### 2.3 Criar unidade e médico

No Postgres do compose não há dados de demonstração: eles só existem no perfil `local` do Scheduling. Crie uma unidade e um médico com o token de enfermeira, pelo Postman (`postman/scheduling-service.postman_collection.json`) ou com `curl`. Anote `UNIT_ID` e `DOCTOR_ID`.

```bash
curl -s -X POST localhost:8082/api/v1/units -H "Authorization: Bearer $ENF" -H 'Content-Type: application/json' -d '{
  "name": "Unidade Teste", "contactEmail": "contato@unidade.teste", "phone": "1130000000",
  "address": {"street": "Rua A", "number": "10", "neighborhood": "Centro", "city": "São Paulo", "state": "SP", "zipCode": "01001000"}
}'
```

O médico precisa de `name`, `email`, `phone`, `crm`, `specialty` e `unitId`. Use, por exemplo, `"specialty": "CARDIOLOGIA"`.

### 2.4 Script que faz o papel do Event Producer

Salve como `publicar-outbox.sh`. Ele publica os eventos pendentes de agendamento e os marca como publicados:

```bash
#!/usr/bin/env bash
set -euo pipefail
SQL="select id, aggregate_id, payload from outbox_events
     where topic = 'architect-hero.scheduling.events' and status = 'PENDING'
     order by created_at"
ROWS=$(docker compose exec -T postgres psql -U postgres -d architect_hero_scheduling -At -F '|' -c "$SQL")
[ -z "$ROWS" ] && { echo "Nenhum evento pendente."; exit 0; }
echo "$ROWS" | cut -d'|' -f2- | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:29092 --topic architect-hero.scheduling.events \
  --property parse.key=true --property key.separator='|'
IDS=$(echo "$ROWS" | cut -d'|' -f1 | sed "s/.*/'&'/" | paste -sd, -)
docker compose exec -T postgres psql -U postgres -d architect_hero_scheduling -c \
  "update outbox_events set status = 'PUBLISHED', processed_at = now() where id in ($IDS)"
echo "Publicados: $(echo "$ROWS" | wc -l)"
```

```bash
chmod +x publicar-outbox.sh
```

Rode o script depois de cada ação no Scheduling.

### 2.5 Cenários

Para todas as consultas, use um **dia útil futuro, entre 8h e 18h**, com mais de 24 horas de antecedência. Exemplo de criação com o token do paciente:

```bash
curl -s -X POST localhost:8082/api/v1/appointments -H "Authorization: Bearer $PAC" -H 'Content-Type: application/json' -d "{
  \"doctorId\": \"$DOCTOR_ID\", \"specialty\": \"CARDIOLOGIA\", \"unitId\": \"$UNIT_ID\",
  \"appointmentDateTime\": \"2027-01-12T10:00:00\", \"patientId\": \"$PACIENTE_ID\",
  \"patientEmail\": \"maria@teste.local\", \"patientPhone\": \"11999998888\", \"beneficiaryName\": \"Maria Paciente\"
}"
./publicar-outbox.sh
```

| # | Cenário | Como fazer | Esperado | CA |
|---|---|---|---|---|
| 1 | Agendamento | Criar a consulta A e publicar | E-mail de confirmação no Mailpit, com médico, unidade, endereço e link; nada de especialidade, telefone ou exames | CA01 |
| 2 | Lembrete programado | `npsql "select type, status, due_at from email_delivery"` | `CONFIRMACAO` como `ENVIADO`; `LEMBRETE` como `PENDENTE`, com `due_at` 24 horas antes da consulta | RF19 |
| 3 | Abrir o link | Abrir o link do e-mail no navegador | Página com Confirmar e Abortar; `confirmation_status` continua `PENDENTE` | CA03 |
| 4 | Confirmar | Clicar em Confirmar e esperar uns 15 segundos | Página de sucesso; `scheduling_response` como `ENTREGUE`; no Scheduling, a consulta A fica `CONFIRMADO` | CA04 |
| 5 | Atualização sem e-mail | Publicar o evento gerado pela confirmação | Nenhum e-mail novo | CA09 |
| 6 | Confirmar de novo | Clicar em Confirmar outra vez | Sucesso, sem nova chamada ao Scheduling | CA06 |
| 7 | Abortar após confirmar | Clicar em Abortar | `409` e contato da unidade na página | CA17 |
| 8 | Abortar | Criar a consulta B, publicar e abortar pelo link | Scheduling marca B como `CANCELADO`; ao publicar o cancelamento, nenhum e-mail de cancelamento | CA05, CA19 |
| 9 | Remarcar | Criar a consulta C, publicar, remarcar com `PUT /appointments/{id}` para outra data e publicar | Dois e-mails: cancelamento de C e confirmação da nova consulta; o link antigo de C dá `409` | CA08 |
| 10 | Cancelamento pela clínica | Criar a consulta D, publicar, cancelar com `DELETE` usando o token de enfermeira e publicar | E-mail de cancelamento | RF27 |
| 11 | Evento duplicado | Voltar um evento para `PENDING` no Scheduling e publicar de novo | Nenhum e-mail novo | CA02 |
| 12 | Evento inválido | Publicar `lixo` no tópico (comando abaixo) e depois criar outra consulta | `lixo` vai para o DLQ e a consulta seguinte recebe e-mail normalmente | CA14 |
| 13 | SMTP fora do ar | `docker compose stop mailpit`, criar consulta, publicar, esperar 1 a 2 minutos e `docker compose start mailpit` | O e-mail chega depois da volta; `attempts` maior que 1 | CA13 |
| 14 | Scheduling fora do ar | `docker compose stop scheduling-service`, confirmar uma consulta pendente e depois `docker compose start scheduling-service` | Paciente vê sucesso; `scheduling_response` fica pendente e vira `ENTREGUE` após a volta | CA16 |
| 15 | Lembrete enviado | `npsql "update email_delivery set due_at = now() where type = 'LEMBRETE' and status = 'PENDENTE'"` e esperar até 1 minuto | E-mail de lembrete: com link se `PENDENTE`, com contato da unidade se `CONFIRMADA` | CA11 (parcial) |

Comandos auxiliares:

```bash
# Cenário 11: voltar o último evento de agendamento para PENDING
docker compose exec -T postgres psql -U postgres -d architect_hero_scheduling -c \
  "update outbox_events set status = 'PENDING' where id = (select id from outbox_events where topic = 'architect-hero.scheduling.events' order by created_at desc limit 1)"

# Cenário 12: publicar um evento inválido
echo 'chave|lixo' | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh \
  --bootstrap-server kafka:29092 --topic architect-hero.scheduling.events \
  --property parse.key=true --property key.separator='|'

# Ver o DLQ
docker compose exec -T kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server kafka:29092 \
  --topic architect-hero.notification.scheduling.dlq --from-beginning --timeout-ms 5000 --property print.headers=true

# Ver o estado do Notification
npsql "select appointment_id, confirmation_status, aborted_by from notification"
npsql "select n.appointment_id, e.type, e.status, e.attempts, e.last_error from email_delivery e join notification n on n.id = e.notification_id"
npsql "select response, status, attempts, last_error from scheduling_response"
```

Para ver o DLQ por esgotamento de tentativas sem esperar 20 minutos, suba o Notification com `NOTIFICATION_RETRY_MAX_ATTEMPTS=2` e `NOTIFICATION_RETRY_INITIAL_DELAY=5s` e repita o cenário 13 sem religar o Mailpit.

### 2.6 Privacidade

```bash
docker compose logs notification-service | grep -i -E 'maria@teste.local|Maria Paciente|token='
```

- [ ] O comando não retorna nada.

## Coberto só pelos testes automáticos

| CA | Motivo |
|---|---|
| CA10, CA12, CA15 | Exigem eventos fora de ordem ou um relógio controlado |
| CA11 | Duas instâncias disputando o mesmo lembrete |
| CA18, CA20 | Respostas específicas do Scheduling e consulta iniciada antes da entrega |
| CA21 | E-mail em retry no momento do cancelamento |

## Resultado

| Parte | Resultado | Observações |
|---|---|---|
| Testes automáticos | Passou | `mvn -pl notification-service -am verify`: BUILD SUCCESS, 212 testes, 0 falhas, 0 erros, 0 ignorados. `NotificationArchitectureTest` passou (2 testes). |
| Cenários 1 a 15 | Passaram (15/15) | Executados em 2026-12-31 com Mailpit, sem SMTP real. Desvios do roteiro: (1) o Scheduling exige data com fuso (`OffsetDateTime`), então usei `2027-01-12T10:00:00-03:00` em vez de `2027-01-12T10:00:00`; (2) a página responde por JavaScript, então os "cliques" foram `POST /confirm` e `POST /abort` com `curl`, o que não cobre o JavaScript do navegador; (3) no cenário 6, a ausência de nova chamada ao Scheduling foi comprovada por `attempts` e `status` de `scheduling_response`, que não mudaram; (4) o Mailpit guarda as mensagens em memória e as perde ao parar (cenário 13). |
| Privacidade | Passou | `grep -i -E 'maria@teste.local\|Maria Paciente\|token='` nos logs do `notification-service` (730 linhas) não retornou nada. |
