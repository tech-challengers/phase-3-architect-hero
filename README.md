# Architect Hero — Plataforma Multi-Module (DDD + Clean Architecture)

Repositório Java **25** + **Spring Boot 4 (`4.1.1`)** Multi-Module com **Maven**, utilizando o módulo [`commons`](commons/README.md) como núcleo compartilhado de regras de negócio, blocos de construção **DDD**, contratos de **Clean Architecture**, **API-First com OpenAPI Generator (`7.28.0`)**, **Outbox Pattern**, **Eventos Kafka**, **RBAC** e governança via **ArchUnit**.

> [!IMPORTANT]
> **Status do Repositório:** A estrutura modular, dependências Maven (Java 25 + Spring Boot 4 + Jackson 3 + OpenAPI Generator), contratos OpenAPI YAML (`API-First`), governança `.gitignore` e todo o módulo `commons` (com testes unitários e ArchUnit) estão implementados. Os 5 microsserviços possuem seus módulos e dependências configurados, prontos para terem suas camadas implementadas pelos respectivos responsáveis.

---

## Arquitetura Geral

```mermaid
flowchart LR
    Client["Cliente / API Gateway"] -->|JWT / CRUD| Auth["1. auth-service"]
    Client -->|Agendamentos + Disponibilidade| Sched["2. scheduling-service"]

    Auth -->|Mesmo Banco| DB[("PostgreSQL - Auth & Scheduling")]
    Sched -->|Transação Entidade + Outbox| DB

    Producer["3. event-producer-service"] -->|Polling Outbox| DB
    Producer -->|registration.events| KafkaReg(("Kafka: registration.events"))
    Producer -->|scheduling.events| KafkaSched(("Kafka: scheduling.events"))

    KafkaReg --> History["5. history-service"]
    KafkaSched --> History
    KafkaSched --> Notif["4. notification-service"]

    Notif -->|SMTP + Confirmação| Patient["Paciente (E-mail / SMS)"]
    Notif --> NotifDB[("PostgreSQL - Notification")]
    History --> HistDB[("PostgreSQL - History")]
```

---

## Módulos do Projeto

| Módulo | Responsável | Responsabilidade Principal | Documentação |
| :--- | :--- | :--- | :--- |
| `commons` | Base Compartilhada | DDD, Clean Architecture, Value Objects, Exceções, Outbox, Contratos Kafka, RBAC e ArchUnit | [commons/README.md](commons/README.md) |
| `auth-service` | `@Nico` | CRUD de Usuários, Autenticação JWT, RBAC (`MEDICO`, `ENFERMEIRA`, `PACIENTE`). Compartilha DB com `scheduling-service` | [auth-service/README.md](auth-service/README.md) |
| `scheduling-service` | `@Caio Soares Paiva` | Regras de disponibilidade e horário comercial, Médicos, Unidades, Endereços, Exames e Outbox transacional | [scheduling-service/README.md](scheduling-service/README.md) |
| `event-producer-service` | `@Mayara Vieira da Silva` | Polling na tabela Outbox e publicação nos tópicos Kafka de cadastro e agendamento | [event-producer-service/README.md](event-producer-service/README.md) |
| `notification-service` | `@Fabricio Moreira Pedroso` | Consumo de agendamentos, envio SMTP com link de confirmação (`CONFIRMADA`/`ABORTADA`) e Scheduler | [notification-service/README.md](notification-service/README.md) |
| `history-service` | `@Lucca Lima de Olivera` | Consumo de cadastro e agendamento, persistência relacional consolidada de histórico e exames | [history-service/README.md](history-service/README.md) |

---

## Estrutura Padrão de Clean Architecture por Microsserviço

Cada microsserviço deve organizar seu código em `br.com.architecthero.<servico>` seguindo estritamente as 3 camadas validadas pelo `CleanArchitectureRules` (`commons`):

```text
br.com.architecthero.<servico>
├── domain              # Entidades, Aggregate Roots, Value Objects, Domain Exceptions e Repository Ports
├── application         # Use Cases (UseCase / CommandUseCase / QueryUseCase), DTOs internos e Output Ports
└── infrastructure      # RestControllers, JPA Entities/Repositories, Kafka Producers/Consumers, Security, Configs
```

### Regras de Dependência (Garantidas via ArchUnit)
1. **Domain** não depende de `application`, `infrastructure`, Spring, JPA, Servlet ou Kafka.
2. **Application** depende apenas de `domain` e `commons`. Nunca importa Spring Web, JPA ou Kafka.
3. **Infrastructure** implementa as portas definidas em `domain`/`application` e faz a cola com Spring Boot, Banco, Kafka e as interfaces geradas pelo **OpenAPI Generator** (`infrastructure.web.api` e `infrastructure.web.dto`).

---

## API-First com OpenAPI Generator (Spring Boot 4 + Jackson 3)

As APIs REST (`auth-service`, `scheduling-service`, `notification-service` e `history-service`) utilizam abordagem **API-First**:
- Os contratos ficam em `src/main/resources/openapi/<servico>-api.yaml`.
- Durante o build (`mvn compile` / `mvn package`), o `openapi-generator-maven-plugin` (`7.28.0`) gera automaticamente em `target/generated-sources/openapi` as interfaces `*Api` (`interfaceOnly=true`, `useSpringBoot4=true`, `useJackson3=true`) e os DTOs no pacote `infrastructure.web`.
- Os controllers de cada serviço devem apenas implementar as interfaces `*Api` geradas, mantendo o contrato OpenAPI como fonte única de verdade.

## Docker e infraestrutura local

O `docker-compose.yml` na raiz orquestra PostgreSQL, Kafka e os cinco módulos de serviço.
Cada serviço tem seu próprio Dockerfile e compila também a dependência `commons` a partir
do contexto da raiz. As imagens finais usam Java 25 JRE Alpine e executam JARs finos com
dependências externas em `lib/`, sem carregar um fat JAR. `commons` é uma biblioteca
compartilhada, portanto não é um container ou serviço independente.

```bash
docker compose up --build -d
docker compose ps
docker compose down
```

Portas locais: Auth `8081`, Scheduling `8082`, Event Producer `8083`, Notification `8084`
e History `8085`. Para subir somente a infraestrutura e executar as aplicações fora do Docker:

```bash
docker compose up -d postgres kafka
```

Aplicações executadas fora do Docker usam `localhost:5432` e `localhost:9092`. Os módulos
Auth, Event Producer, Notification e History têm atualmente apenas o bootstrap Spring Boot
necessário para gerar e iniciar as imagens; suas funcionalidades de negócio seguem pendentes.
As collections Postman ficam em [`postman/`](postman/), centralizadas na raiz do monorepo.

---

## Governança e Fluxo de Trabalho (Git / PR)

- **Stack:** Java 25, Spring Boot `4.1.1`, Jackson 3 (`tools.jackson`), SpringDoc `3.2.1`, ArchUnit `1.5.1`.
- **Pull Requests:** Mínimo de **1 aprovação**, sendo **2 aprovações o ideal** para merge na `main`.
- **`.gitignore`:** Já configurado para impedir envio de arquivos do IntelliJ IDEA (`.idea/`, `*.iml`), `target/`, `.env`, logs e arquivos de sistema.
- **Build, Geração OpenAPI e Testes:**
  ```bash
  mvn clean package
  ```
- **Empacotamento executável:** Os cinco módulos de serviço têm bootstraps `@SpringBootApplication` e geram imagens pelo compose da raiz. As funcionalidades de negócio dos módulos além de Scheduling ainda precisam ser implementadas.
