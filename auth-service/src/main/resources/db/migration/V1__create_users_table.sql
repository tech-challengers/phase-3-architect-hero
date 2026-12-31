-- Auth Service: tabela de usuários (MEDICO, ENFERMEIRA, PACIENTE)
CREATE TABLE IF NOT EXISTS users (
    id             UUID         PRIMARY KEY,
    name           VARCHAR(150) NOT NULL,
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(255) NOT NULL,
    role           VARCHAR(20)  NOT NULL,
    birth_date     DATE         NOT NULL,
    marital_status VARCHAR(20)  NOT NULL,
    phone          VARCHAR(15)  NOT NULL,
    created_at     TIMESTAMPTZ  NOT NULL,
    updated_at     TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('MEDICO', 'ENFERMEIRA', 'PACIENTE')),
    CONSTRAINT ck_users_marital_status CHECK (marital_status IN ('SOLTEIRO', 'CASADO', 'DIVORCIADO', 'VIUVO', 'UNIAO_ESTAVEL'))
);

CREATE INDEX IF NOT EXISTS idx_users_role ON users (role);
