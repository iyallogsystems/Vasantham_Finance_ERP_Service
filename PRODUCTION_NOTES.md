# Production notes

Check these on every new deployment.

## Document storage location (must be set on deployment)

Customer photos, Aadhaar, PAN and pledge documents are kept as files. The database stores only their location.

- **Update the document location for the production server.** Do not use a developer's local folder.
- Planned setting: `DOCUMENT_STORAGE_PATH`, for example `/var/finance-erp/documents`. The upload feature is not built yet, so nothing reads it today.
- Keep the folder outside the application folder, so a new release does not delete it.
- Only the service's user account should be able to read it. It must not be served directly by the web server.
- Back it up together with the database.

## Environment variables

| Name | Value |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` (without it, the service starts as `local`) |
| `SPRING_DATASOURCE_URL` | Production PostgreSQL URL |
| `SPRING_DATASOURCE_USERNAME` | Production database user |
| `SPRING_DATASOURCE_PASSWORD` | Keep it out of Git |

## Database

- Create an empty database and user first. Flyway creates the tables when the service starts.
- Take a backup before every release, and test a restore regularly.
- Test new migration scripts on a copy of production data.
- Never edit a migration that has already run, and never run `flyway clean`.

## Before first use

- Add the bank accounts and create the first admin user, with no default password.
- Check the branch and financial year.
- Import opening balances and existing loans, and check the trial balance.

## Sensitive data

- Keep the key that encrypts Aadhaar and PAN numbers outside Git and the database, and back it up safely. Without it, the numbers cannot be read.
- Use HTTPS only.
- Do not copy real customer data to developer machines without masking it.
