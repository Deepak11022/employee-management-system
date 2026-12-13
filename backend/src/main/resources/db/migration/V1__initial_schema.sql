-- Employee Management System - initial schema (MySQL 8)
-- Flyway migration V1. All tables InnoDB, UTF-8MB4.

SET NAMES utf8mb4;

-- ---------- users ----------
CREATE TABLE users (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    email           VARCHAR(255) NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    role            VARCHAR(20)  NOT NULL,
    enabled         BOOLEAN      NOT NULL DEFAULT TRUE,
    last_login_at   DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT ck_users_role CHECK (role IN ('ADMIN', 'HR', 'EMPLOYEE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_users_role ON users (role);

-- ---------- departments ----------
CREATE TABLE departments (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    name             VARCHAR(150) NOT NULL,
    code             VARCHAR(50)  NOT NULL,
    description      VARCHAR(500) NULL,
    head_employee_id BIGINT       NULL,
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_departments_name UNIQUE (name),
    CONSTRAINT uk_departments_code UNIQUE (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- employees ----------
CREATE TABLE employees (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    employee_code     VARCHAR(50)  NOT NULL,
    first_name        VARCHAR(100) NOT NULL,
    last_name         VARCHAR(100) NOT NULL,
    email             VARCHAR(255) NOT NULL,
    phone             VARCHAR(30)  NULL,
    date_of_birth     DATE         NULL,
    gender            VARCHAR(30)  NULL,
    address           VARCHAR(500) NULL,
    joining_date      DATE         NOT NULL,
    designation       VARCHAR(100) NOT NULL,
    department_id     BIGINT       NULL,
    employment_type   VARCHAR(30)  NOT NULL,
    employment_status VARCHAR(30)  NOT NULL DEFAULT 'ACTIVE',
    manager_id        BIGINT       NULL,
    profile_image     VARCHAR(500) NULL,
    user_id           BIGINT       NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    deleted_at        DATETIME(6)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_employees_employee_code UNIQUE (employee_code),
    CONSTRAINT uk_employees_email UNIQUE (email),
    CONSTRAINT uk_employees_user_id UNIQUE (user_id),
    CONSTRAINT fk_employees_department FOREIGN KEY (department_id) REFERENCES departments (id) ON DELETE SET NULL,
    CONSTRAINT fk_employees_manager FOREIGN KEY (manager_id) REFERENCES employees (id) ON DELETE SET NULL,
    CONSTRAINT fk_employees_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_employees_type CHECK (employment_type IN ('FULL_TIME','PART_TIME','CONTRACT','INTERN','TEMPORARY','CONSULTANT')),
    CONSTRAINT ck_employees_status CHECK (employment_status IN ('ACTIVE','INACTIVE','ON_LEAVE','PROBATION','NOTICE_PERIOD','TERMINATED','RESIGNED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_employees_department ON employees (department_id);
CREATE INDEX idx_employees_status ON employees (employment_status);
CREATE INDEX idx_employees_last_name ON employees (last_name);
CREATE INDEX idx_employees_joining_date ON employees (joining_date);
CREATE INDEX idx_employees_manager ON employees (manager_id);
CREATE INDEX idx_employees_deleted_at ON employees (deleted_at);

-- department head (declared after employees exists)
ALTER TABLE departments
    ADD CONSTRAINT fk_departments_head_employee FOREIGN KEY (head_employee_id) REFERENCES employees (id) ON DELETE SET NULL;
CREATE INDEX idx_departments_head ON departments (head_employee_id);

-- ---------- attendance ----------
CREATE TABLE attendance (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    employee_id     BIGINT       NOT NULL,
    attendance_date DATE         NOT NULL,
    check_in_at     DATETIME(6)  NULL,
    check_out_at    DATETIME(6)  NULL,
    working_hours   DECIMAL(5,2) NOT NULL DEFAULT 0.00,
    status          VARCHAR(20)  NOT NULL DEFAULT 'PRESENT',
    remarks         VARCHAR(500) NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_employee_date UNIQUE (employee_id, attendance_date),
    CONSTRAINT fk_attendance_employee FOREIGN KEY (employee_id) REFERENCES employees (id) ON DELETE RESTRICT,
    CONSTRAINT ck_attendance_status CHECK (status IN ('PRESENT','ABSENT','HALF_DAY','LEAVE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_attendance_date ON attendance (attendance_date);
CREATE INDEX idx_attendance_status ON attendance (status);
CREATE INDEX idx_attendance_employee_date ON attendance (employee_id, attendance_date);
CREATE INDEX idx_attendance_date_status ON attendance (attendance_date, status);

-- ---------- leave types ----------
CREATE TABLE leave_types (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    name          VARCHAR(100) NOT NULL,
    description   VARCHAR(500) NULL,
    annual_quota  DECIMAL(5,1) NULL,
    paid          BOOLEAN      NOT NULL DEFAULT TRUE,
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_leave_types_name UNIQUE (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- leave requests ----------
CREATE TABLE leave_requests (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    employee_id       BIGINT       NOT NULL,
    leave_type_id     BIGINT       NOT NULL,
    start_date        DATE         NOT NULL,
    end_date          DATE         NOT NULL,
    number_of_days    DECIMAL(5,1) NOT NULL,
    reason            VARCHAR(1000) NULL,
    status            VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    approved_by       BIGINT       NULL,
    approval_remarks  VARCHAR(1000) NULL,
    approved_at       DATETIME(6)  NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_leave_employee FOREIGN KEY (employee_id) REFERENCES employees (id) ON DELETE RESTRICT,
    CONSTRAINT fk_leave_type FOREIGN KEY (leave_type_id) REFERENCES leave_types (id) ON DELETE RESTRICT,
    CONSTRAINT fk_leave_approved_by FOREIGN KEY (approved_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_leave_status CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED')),
    CONSTRAINT ck_leave_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_leave_days CHECK (number_of_days > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_leave_employee_dates ON leave_requests (employee_id, start_date, end_date);
CREATE INDEX idx_leave_employee_status ON leave_requests (employee_id, status);
CREATE INDEX idx_leave_status ON leave_requests (status);
CREATE INDEX idx_leave_type_status ON leave_requests (leave_type_id, status);
CREATE INDEX idx_leave_created_at ON leave_requests (created_at);

-- ---------- refresh tokens ----------
CREATE TABLE refresh_tokens (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    token_hash  VARCHAR(128) NOT NULL,
    user_id     BIGINT       NOT NULL,
    expires_at  DATETIME(6)  NOT NULL,
    revoked     BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id, revoked, expires_at);

-- ---------- notifications ----------
CREATE TABLE notifications (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    recipient_user_id BIGINT       NOT NULL,
    type              VARCHAR(40)  NOT NULL DEFAULT 'SYSTEM',
    title             VARCHAR(200) NOT NULL,
    message           VARCHAR(2000) NOT NULL,
    is_read           BOOLEAN      NOT NULL DEFAULT FALSE,
    entity_type       VARCHAR(50)  NULL,
    entity_id         BIGINT       NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_notifications_recipient_read ON notifications (recipient_user_id, is_read, created_at);
CREATE INDEX idx_notifications_entity ON notifications (entity_type, entity_id);

-- ---------- audit logs ----------
CREATE TABLE audit_logs (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    actor_user_id  BIGINT       NULL,
    action         VARCHAR(100) NOT NULL,
    entity_type    VARCHAR(50)  NOT NULL,
    entity_id      BIGINT       NULL,
    details        VARCHAR(2000) NULL,
    ip_address     VARCHAR(64)  NULL,
    created_at     DATETIME(6)  NOT NULL,
    updated_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_audit_actor_created ON audit_logs (actor_user_id, created_at);
CREATE INDEX idx_audit_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_created_at ON audit_logs (created_at);
