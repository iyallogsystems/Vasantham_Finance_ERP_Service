# Production notes

Check these on every new deployment.

## Document storage location (must be set on deployment)

Customer photos, Aadhaar, PAN and pledge documents are kept as files. The database stores only their location.

- **Update the document location for the production server.** Do not use a developer's local folder.
- Setting: `DOCUMENT_STORAGE_PATH`, for example `D:\finance-erp\documents`. Customer card uploads are saved there.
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
| `FINANCE_CRYPTO_KEY` | Base64 of 32 random bytes. Keep it out of Git |
| `DOCUMENT_STORAGE_PATH` | Folder for card files |
| `FINANCE_CORS_ALLOWED_ORIGINS` | Address of the UI as the LAN PCs open it, for example `http://192.168.1.10:[*]` |
| `FINANCE_DEFAULT_USER_ID` | `app_user` id recorded until login is built. Without it, uploads and financial saves are refused. Bank accounts can be added or changed only if this user is active and has the `ADMIN` role |
| `LOG_FILE` | Optional. Default `logs/finance-erp.log` |

## Local network (one server PC, three others)

- Give the server PC a fixed IP address. The other PCs use `http://<that address>:8080`.
- Allow inbound TCP 8080 in the server PC firewall, for the private network only.
- Do not open the PostgreSQL port (5432) to the network. Only the service, on the same PC, needs it.
- **There is no login yet.** Anyone on the network can call every API, including full Aadhaar and PAN. Do not load real customer data until login exists.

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
