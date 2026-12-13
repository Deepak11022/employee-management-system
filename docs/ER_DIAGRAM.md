# Database ER Diagram

MySQL 8 · InnoDB · `employee_management`. Migration `V1__initial_schema.sql`, seeds `V2`. Timestamps `created_at`/`updated_at` on all tables. Surrogate `BIGINT` PKs. `users`, `employees`, `departments`, `attendance`, `leave_types`, `leave_requests`, `refresh_tokens`, `notifications`, `audit_logs`. 

```mermaid
erDiagram
    users ||--o| employees : "login account (user_id)"
    users ||--o{ refresh_tokens : owns
    users ||--o{ notifications : receives
    users ||--o{ audit_logs : actor
    users ||--o{ leave_requests : "approved_by"
    departments ||--o{ employees : "department_id"
    departments ||--o| employees : "head_employee_id"
    employees ||--o{ employees : "manager_id"
    employees ||--o{ attendance : records
    employees ||--o{ leave_requests : requests
    leave_types ||--o{ leave_requests : type

    users {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar role "ADMIN|HR|EMPLOYEE"
        bool enabled
        datetime last_login_at
        datetime created_at
        datetime updated_at
    }
    employees {
        bigint id PK
        varchar employee_code UK
        varchar first_name
        varchar last_name
        varchar email UK
        varchar phone
        date date_of_birth
        varchar gender
        varchar address
        date joining_date
        varchar designation
        bigint department_id FK
        varchar employment_type
        varchar employment_status
        bigint manager_id FK
        varchar profile_image
        bigint user_id UK FK
        datetime created_at
        datetime updated_at
        datetime deleted_at "soft delete"
    }
    departments {
        bigint id PK
        varchar name UK
        varchar code UK
        varchar description
        bigint head_employee_id FK
        datetime created_at
        datetime updated_at
    }
    attendance {
        bigint id PK
        bigint employee_id FK
        date attendance_date
        datetime check_in_at
        datetime check_out_at
        decimal working_hours
        varchar status "PRESENT|ABSENT|HALF_DAY|LEAVE"
        varchar remarks
        datetime created_at
        datetime updated_at
        unique employee_id_attendance_date "UK(employee_id, attendance_date)"
    }
    leave_types {
        bigint id PK
        varchar name UK
        varchar description
        decimal annual_quota "NULL = unlimited"
        bool paid
        bool active
        datetime created_at
        datetime updated_at
    }
    leave_requests {
        bigint id PK
        bigint employee_id FK
        bigint leave_type_id FK
        date start_date
        date end_date
        decimal number_of_days
        varchar reason
        varchar status "PENDING|APPROVED|REJECTED|CANCELLED"
        bigint approved_by FK
        varchar approval_remarks
        datetime approved_at
        datetime created_at
        datetime updated_at
    }
    refresh_tokens {
        bigint id PK
        varchar token_hash UK
        bigint user_id FK
        datetime expires_at
        bool revoked
        datetime created_at
        datetime updated_at
    }
    notifications {
        bigint id PK
        bigint recipient_user_id FK
        varchar type
        varchar title
        varchar message
        bool is_read
        varchar entity_type
        bigint entity_id
        datetime created_at
        datetime updated_at
    }
    audit_logs {
        bigint id PK
        bigint actor_user_id FK
        varchar action
        varchar entity_type
        bigint entity_id
        varchar details
        varchar ip_address
        datetime created_at
        datetime updated_at
    }
```

## Indexes (in addition to PK / UK)
- `employees`: `department_id`, `employment_status`, `last_name`, `joining_date`, `manager_id`, `deleted_at`
- `attendance`: `attendance_date`, `status`, `(employee_id, attendance_date)`, `(attendance_date, status)`
- `leave_requests`: `(employee_id, start_date, end_date)`, `(employee_id, status)`, `status`, `(leave_type_id, status)`, `created_at`
- `refresh_tokens`: `(user_id, revoked, expires_at)`
- `notifications`: `(recipient_user_id, is_read, created_at)`, `(entity_type, entity_id)`
- `audit_logs`: `(actor_user_id, created_at)`, `(entity_type, entity_id)`, `created_at`

## Cardinality summary
Users 1—(0..1) Employee · Department 1—N Employee · Department 1—(0..1 head) Employee · Employee 1—N self-reports · Employee 1—N Attendance · Employee 1—N LeaveRequest · LeaveType 1—N LeaveRequest · User 1—N RefreshToken · User 1—N Notification · User 1—N AuditLog(actor) · User 1—N LeaveRequest(approver).
