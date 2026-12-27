# Intermond

An assistant for freight forwarders. It reads your Outlook mail and OneDrive files, uses AI to find the
invoices and loads in them, and tells you which emails need a reply first.
Built with Java 17, Spring Boot 4, PostgreSQL 16, Docker, Kubernetes and GitHub Actions.

## Try it without accounts or keys

You need **JDK 17** and **Docker Desktop** (running). Maven comes with the project (`mvnw`). The commands are
for Windows PowerShell; on Linux or macOS write `./mvnw` instead of `.\mvnw.cmd`.

```powershell
git clone https://github.com/TUES-PBL-2026-2027/11V_13_Ivan_Aleksandrov.git intermond
cd intermond
.\mvnw.cmd spring-boot:test-run
```

Open http://localhost:8081. The data is invented and you are already signed in. Stop it with `Ctrl+C`.

## Setup with your own accounts

1. Create your settings file:

   ```powershell
   Copy-Item .env.example .env
   ```

2. In the [Microsoft Entra admin center](https://entra.microsoft.com), register an app (single tenant):
   - Redirect URIs, type *Web*: `http://localhost:8080/login/oauth2/code/entra` and
     `http://localhost:30080/login/oauth2/code/entra`
   - Delegated Microsoft Graph permissions: `User.Read`, `Mail.Read`, `Mail.Send`, `Files.Read.All`, `offline_access`
   - A client secret
3. Fill in `.env`. Each value is explained there.

## Run

```powershell
docker compose up -d --build
```

Open http://localhost:8080. The database tables are created at the first start. Stop it with
`docker compose down`; the data is kept.

**While developing:** `docker compose up -d db`, then `.\mvnw.cmd spring-boot:run` (same address, so do not
run both).

## Build

```powershell
.\mvnw.cmd verify
```

This runs the tests (Docker must be running) and builds the jar in `target/`.

## More

- [Architecture and design patterns](docs/architecture.md)
- [Development: tests, debugging, troubleshooting](docs/development.md)
- [Deployment: Kubernetes, CI/CD, production](docs/deployment.md)
- [Security: what protects the app, and the attack tests](docs/security.md)
