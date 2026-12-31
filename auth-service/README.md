# `auth-service` — Microsserviço 1 (`@Nico`)

Cadastro de usuários, autenticação com **JWT** e controle de acesso por perfil (**RBAC**: `MEDICO`, `ENFERMEIRA`, `PACIENTE`).
Toda criação, atualização ou exclusão de usuário grava um evento na tabela **`outbox_events`** na mesma transação, para o `event-producer-service` publicar no tópico `architect-hero.registration.events` (consumido pelo `history-service`).

## Arquitetura (Clean Architecture + DDD)

```
br.com.architecthero.auth
├── AuthServiceApplication
├── domain
│   ├── model        User (Aggregate Root), PasswordHash (VO)
│   ├── event        UserChangedEvent (DomainEvent -> USER_CREATED/UPDATED/DELETED)
│   ├── repository   UserRepository (porta)
│   └── exception    EmailAlreadyRegisteredException
├── application
│   ├── dto          Commands e Results
│   ├── port         PasswordHasher, TokenIssuer, TransactionRunner
│   └── usecase      Register, Authenticate, GetById, List, Update, Delete, EnsureInitialDoctor
└── infrastructure
    ├── persistence  JPA (users), adapter do UserRepository, TransactionRunner com Spring
    ├── outbox       OutboxEventPublisher (EventPublisher do commons -> outbox_events)
    ├── security     JWT (jjwt), filtro Bearer, SecurityConfig, BCrypt, SecurityContextPort
    ├── web          Controllers que implementam AuthApi/UsersApi (OpenAPI Generator) + ExceptionHandler
    └── config       Registro dos casos de uso como beans e criação do primeiro médico
```

- Os casos de uso **não usam anotações do Spring**: são registrados em `UseCaseConfig` e a transação é feita pela porta `TransactionRunner`.
- As regras de camadas são validadas pelo `AuthArchitectureTest` (`CleanArchitectureRules` do commons).

## Endpoints

| Método | Rota | Acesso |
|--------|------|--------|
| `POST` | `/api/v1/auth/login` | Público |
| `POST` | `/api/v1/users` | Público só para `PACIENTE`; `ENFERMEIRA` cadastra `PACIENTE`; `MEDICO` cadastra qualquer perfil |
| `GET` | `/api/v1/users` | `MEDICO`, `ENFERMEIRA` |
| `GET` | `/api/v1/users/{userId}` | `MEDICO`, `ENFERMEIRA`; `PACIENTE` só o próprio |
| `PUT` | `/api/v1/users/{userId}` | `MEDICO` qualquer (inclusive trocar perfil); `ENFERMEIRA` pacientes e o próprio; `PACIENTE` só o próprio (sem trocar perfil) |
| `DELETE` | `/api/v1/users/{userId}` | Só `MEDICO` (não pode excluir a si mesmo) |

Envie o token no header `Authorization: Bearer <accessToken>`.
Erros seguem o formato `ProblemDetail` (RFC 9457) com o campo `code` das exceções do commons:
`400` validação, `401` não autenticado/credenciais inválidas, `403` sem permissão, `404` não encontrado, `409` e-mail duplicado, `422` regra de negócio.

### Token JWT

Claims (constantes de `JwtClaims`): `uid`, `name`, `email`, `role` (`MEDICO`/`ENFERMEIRA`/`PACIENTE`), `token_type=ACCESS`, além de `iss`, `sub`, `iat`, `exp`. Assinado com HMAC-SHA usando `auth.jwt.secret`.
Os outros serviços podem validar o token com a **mesma chave secreta** e montar o `AuthenticatedUser` a partir dessas claims.

## Primeiro usuário (bootstrap)

Como só um `MEDICO` pode cadastrar médicos e enfermeiras, na subida da aplicação é criado (se ainda não existir) um médico padrão:

- e-mail: `admin.medico@architecthero.com`
- senha: `Admin@123`

Configurável pelas variáveis `AUTH_BOOTSTRAP_*`. Desligue com `AUTH_BOOTSTRAP_ENABLED=false`.

## Banco de dados

- PostgreSQL compartilhado com o `scheduling-service`.
- Migrations Flyway em `src/main/resources/db/migration`:
  - `V1__create_users_table.sql`
  - `V2__create_outbox_events_table.sql` (`CREATE TABLE IF NOT EXISTS`, compartilhada com o scheduling)
- O histórico do Flyway deste serviço fica em `flyway_schema_history_auth` para não conflitar com as migrations do scheduling.

## Como executar

Pré-requisitos: JDK 25, Maven, PostgreSQL rodando (ex.: `docker run -d --name pg -e POSTGRES_DB=architect_hero -e POSTGRES_PASSWORD=postgres -p 5432:5432 postgres:17`).

```bash
# na raiz do repositório
mvn clean package -pl auth-service -am
java -jar auth-service/target/auth-service-1.0.0-SNAPSHOT.jar
```

Ou no IntelliJ: rode a classe `AuthServiceApplication`.

| Variável | Padrão |
|----------|--------|
| `AUTH_SERVICE_PORT` | `8081` |
| `AUTH_DB_URL` | `jdbc:postgresql://localhost:5432/architect_hero` |
| `AUTH_DB_USERNAME` / `AUTH_DB_PASSWORD` | `postgres` / `postgres` |
| `AUTH_JWT_SECRET` | segredo de desenvolvimento (mínimo 32 caracteres) |
| `AUTH_JWT_EXPIRATION` | `1h` |

Swagger UI: http://localhost:8081/swagger-ui.html

## Testes

```bash
mvn test -pl auth-service -am
```

- `UserTest`: regras e eventos do agregado.
- `RegisterUserUseCaseTest`, `AuthenticateUserUseCaseTest`, `UserAccessRulesTest`: casos de uso e matriz RBAC (sem Spring, com dublês em `support/`).
- `AuthArchitectureTest`: regras de Clean Architecture com ArchUnit.

## Collection Postman

`postman/auth-service.postman_collection.json`: o request de login salva o token automaticamente na variável `token`.
