# Users and security module

Records who can do what, and who did it. `BRANCH` belongs to the [accounting module](01-accounting.md).

```mermaid
erDiagram
    APP_USER ||--o{ USER_ROLE : has
    ROLE ||--o{ USER_ROLE : assigned
    ROLE ||--o{ ROLE_PERMISSION : grants
    PERMISSION ||--o{ ROLE_PERMISSION : included
    BRANCH ||--o{ APP_USER : employs
    APP_USER ||--o{ LOGIN_ACTIVITY : logs
    APP_USER ||--o{ AUDIT_LOG : performs

    APP_USER {
        bigint id PK
        bigint branch_id FK
        varchar username UK
        varchar password_hash
        boolean is_active
    }
    ROLE {
        bigint id PK
        varchar name UK "ADMIN MANAGER EMPLOYEE"
    }
    PERMISSION {
        bigint id PK
        varchar code UK "DUE_ENTRY LOAN_CREATE LOAN_CLOSE"
    }
    USER_ROLE {
        bigint user_id PK
        bigint role_id PK
    }
    ROLE_PERMISSION {
        bigint role_id PK
        bigint permission_id PK
    }
    LOGIN_ACTIVITY {
        bigint id PK
        bigint user_id FK
        timestamptz login_at
        varchar ip_address
        boolean success
    }
    AUDIT_LOG {
        bigint id PK
        bigint user_id FK
        varchar entity_name
        bigint entity_id
        varchar action
        jsonb old_value
        jsonb new_value
        timestamptz created_at
    }
```
