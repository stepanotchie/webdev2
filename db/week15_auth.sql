-- ============================================================================
-- Pet Clinic database - week15_auth.sql        (WEBDEV2 week 15 / F3)
-- PREREQUISITE: schema.sql, seed.sql and views.sql have already been run on the same database.
-- Adds ONE table: staff_account = the people who may LOG IN to the clinic system.
--
-- Why a new table? app_user is the pet OWNER (a client of the clinic). Owners never log in, so I must not
-- reuse that table for passwords or roles. Staff are a different kind of person.
--
-- This file contains NO accounts and NO passwords. Accounts are created by the provisioning step
-- (see docs/week15/checkpoint.md) so that every password hash comes from a password I chose myself.
-- ============================================================================

CREATE TABLE staff_account (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    username        VARCHAR(50)  NOT NULL,
    password_hash   VARCHAR(100) NOT NULL,                 -- a BCrypt hash, never the password
    role_name       VARCHAR(20)  NOT NULL,
    account_status  VARCHAR(10)  NOT NULL DEFAULT 'ACTIVE',
    created_at      DATE         NOT NULL DEFAULT (CURRENT_DATE),
    CONSTRAINT pk_staff_account          PRIMARY KEY (id),
    CONSTRAINT uk_staff_account_username UNIQUE (username),
    CONSTRAINT chk_staff_account_role    CHECK (role_name IN ('READER', 'MANAGER')),
    CONSTRAINT chk_staff_account_status  CHECK (account_status IN ('ACTIVE', 'DISABLED')),
    -- Safety net: a BCrypt hash is exactly 60 characters and starts with $2a$, $2b$ or $2y$.
    -- A plaintext password cannot pass this check, even if some script tries to insert one by mistake.
    CONSTRAINT chk_staff_account_hash    CHECK (CHAR_LENGTH(password_hash) = 60 AND password_hash LIKE '$2_$__$%')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
