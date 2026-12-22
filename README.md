# Intermond

An assistant for freight forwarders. It reads your Outlook mail and OneDrive files, uses AI to find the
invoices and loads in them, and tells you which emails need a reply first.

**Use cases**

1. **Read the inbox.** Sign in with Microsoft; new emails are classified as invoice, load or unrelated.
2. **Confirm data.** Check the company, amount or route the AI read from an email, correct it and save it.
3. **Work through the to-dos.** Unanswered business emails, most urgent first, with a drafted reply.
   A to-do closes by itself once you answer.
4. **Browse files.** New OneDrive files get a type and a short summary.
5. **Browse Zeron reports** (sample data for now) and **ask the AI chat**.

**Built with** Java 17, Spring Boot 4, PostgreSQL 16, Thymeleaf, Claude API, Microsoft Graph, Docker,
Kubernetes, GitHub Actions.

- [Setup](#setup) · [Run](#run) · [Test](#test) · [Kubernetes](#kubernetes) · [CI/CD](#cicd)
- [Architecture](#architecture) · [Design patterns](#design-patterns) · [Troubleshooting](#troubleshooting)

## Setup

You need **JDK 17** and **Docker Desktop**. Maven comes with the project (`mvnw`). The commands are for
Windows PowerShell; on Linux or macOS write `./mvnw` instead of `.\mvnw.cmd`.

1. Clone the repository and create your settings file:

   ```powershell
   git clone https://github.com/TUES-PBL-2026-2027/11V_13_Ivan_Aleksandrov.git intermond
   cd intermond
   Copy-Item .env.example .env
   ```

2. In the [Microsoft Entra admin center](https://entra.microsoft.com), register an app (single tenant):
   - Redirect URIs, type *Web*: `http://localhost:8080/login/oauth2/code/entra` and
     `http://localhost:30080/login/oauth2/code/entra`
   - Delegated Microsoft Graph permissions: `User.Read`, `Mail.Read`, `Files.Read.All`, `offline_access`
   - A client secret
3. Fill in `.env`. Each value is explained there.

## Run

**While developing:** the database in Docker, the app from the source code.

```powershell
docker compose up -d db
.\mvnw.cmd spring-boot:run
```

**Everything in Docker:**

```powershell
docker compose up -d --build
```

Both serve http://localhost:8080, so run only one of them at a time. The database tables are created at
the first start.

| Task | Command |
|---|---|
| Stop the app started with Maven | `Ctrl+C` |
| Show the containers | `docker compose ps` |
| Follow the app's log | `docker compose logs -f web` |
| Stop the app container, keep the database | `docker compose stop web` |
| Stop everything, keep the data | `docker compose down` |
| Stop everything and **delete the data** | `docker compose down -v` |
| Open the database | `docker compose exec db sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB'` |
| Check that the app is healthy | `curl.exe http://localhost:8080/actuator/health` |

## Test

Docker must be running, as some tests start a real PostgreSQL. No test calls Microsoft or Claude, so they
need no keys and cost nothing.

```powershell
.\mvnw.cmd test
```

| Task | Command |
|---|---|
| One test class | `.\mvnw.cmd test "-Dtest=TodoSyncServiceTest"` |
| Only the fast tests, without Docker | `.\mvnw.cmd test "-Dtest=*ServiceTest,*CoordinatorTest,Graph*Test,Claude*Test"` |
| Build the jar, tests included | `.\mvnw.cmd verify` |

## Kubernetes

Enable Kubernetes in Docker Desktop (Settings > Kubernetes). First deployment, by hand:

```powershell
docker compose build web
kubectl apply -f k8s/namespace.yaml
kubectl -n intermond create secret generic intermond-secrets --from-env-file=.env
kubectl apply -k k8s
kubectl -n intermond rollout status deployment/web
```

The app is on http://localhost:30080. After this, every push deploys by itself (see [CI/CD](#cicd)).

| Task | Command |
|---|---|
| Show the pods | `kubectl get pods -n intermond` |
| Watch a rolling update | `kubectl get pods -n intermond -w` |
| Show everything | `kubectl get all,pvc,configmap,secret -n intermond` |
| Follow the app's log | `kubectl logs -f deployment/web -n intermond` |
| Find out why a pod does not start | `kubectl describe pod -l app=web -n intermond` |
| Which version is running | `kubectl get deployment web -n intermond -o wide` |
| Names of the environment variables | `kubectl exec deployment/web -n intermond -- sh -c 'env \| cut -d= -f1 \| sort'` |
| Open the database | `kubectl exec -it postgres-0 -n intermond -- sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB'` |
| Restart the app | `kubectl rollout restart deployment/web -n intermond` |
| Go back to the previous version | `kubectl rollout undo deployment/web -n intermond` |
| Public address of the tunnel | `kubectl logs deployment/cloudflared -n intermond` |
| Turn the public tunnel off | `kubectl scale deployment cloudflared -n intermond --replicas=0` |

**After changing `.env`**, replace the Secret and restart the app:

```powershell
kubectl delete secret intermond-secrets -n intermond
kubectl -n intermond create secret generic intermond-secrets --from-env-file=.env
kubectl rollout restart deployment/web -n intermond
```

**Prove that the data survives:** delete the database pod, wait for the new one, and reload the page.

```powershell
kubectl delete pod postgres-0 -n intermond
kubectl get pods -n intermond -w
```

`kubectl delete -k k8s` removes everything, **including the Secret**; create it again before the next deploy.

```mermaid
flowchart LR
    user([Browser]) -->|localhost:30080| websvc
    ms[Microsoft Graph] -->|webhooks| cf
    subgraph ns [namespace intermond]
        websvc[Service web<br>NodePort] --> web[Deployment web]
        cf[Deployment cloudflared<br>public tunnel] --> websvc
        web --> pgsvc[Service postgres<br>ClusterIP] --> pg[StatefulSet postgres]
        pg --> pvc[(PVC + PV)]
        conf[ConfigMap + Secret] -.-> web
        conf -.-> pg
    end
```

## CI/CD

Every push to `main` or `java-rewrite` runs [ci-cd.yml](.github/workflows/ci-cd.yml):

```mermaid
flowchart LR
    push([git push]) --> test[build-test<br>GitHub runner] --> image[image<br>push to Docker Hub,<br>tag = commit SHA] --> deploy[deploy<br>runner on the PC] --> k8s[Kubernetes<br>rolling update]
```

A pull request runs only the tests.

**Set up once:** in the repository settings under *Secrets and variables > Actions*, add the variable
`DOCKERHUB_USERNAME` and the secret `DOCKERHUB_TOKEN`. Under *Actions > Runners*, add a self-hosted runner
and follow GitHub's steps in the folder `actions-runner` (Git ignores it).

**Every time:** the deploy step waits until the runner is on.

```powershell
cd actions-runner
.\run.cmd
```

Then, in another terminal:

```powershell
git add .
git commit -m "Describe the change"
git push
```

More about the pipeline: [docs/intermond-cicd.pdf](docs/intermond-cicd.pdf).

## Architecture

Dependencies point one way. The business logic knows only interfaces, so the database, the AI provider or
the mail service can be replaced without changing it.

```mermaid
flowchart TD
    web["<b>web</b><br>pages, forms, webhook endpoint"] --> service["<b>service</b><br>business logic"]
    service --> repository["<b>repository</b><br>interfaces to the data"]
    service --> port["<b>port</b><br>interfaces to other systems"]
    web -->|Zeron menu| port
    infrastructure["<b>infrastructure</b><br>Claude, Graph and Zeron clients"] -.->|implements| port
    repository --> db[(PostgreSQL)]
    infrastructure --> ext([Claude API, Microsoft Graph])
```

| Package | Job |
|---|---|
| [web](src/main/java/com/intermond/web) | Turns requests into calls to services. No business rules, no SQL. |
| [service](src/main/java/com/intermond/service) | Syncs, to-dos, confirmations, subscriptions, chat limit. |
| [port](src/main/java/com/intermond/port) | What we need from the AI, mailbox, drive and Zeron, as interfaces. |
| [infrastructure](src/main/java/com/intermond/infrastructure) | The only code that talks to those systems. |
| [repository](src/main/java/com/intermond/repository) | Spring Data interfaces with only the methods we use. |
| [domain](src/main/java/com/intermond/domain) | Entities and values, used by all layers. |
| [config](src/main/java/com/intermond/config) | Security, scheduling, the Claude client. |

**How an email becomes a to-do:** Microsoft calls the webhook. `ChangeNotificationService` checks the shared
secret and collects bursts for 7 seconds. `SyncCoordinator` starts a sync in the background, one at a time per
user. `MailSyncService` analyses only new or changed emails, and `TodoSyncService` updates the to-dos.

The tables are created by [Flyway migrations](src/main/resources/db/migration). The design is in
[docs/intermond-database.pdf](docs/intermond-database.pdf).

## Design patterns

### Strategy: one handler per kind of email

- **Problem:** invoices and loads have different fields to read and save. An `if` for each kind would be
  repeated in the sync and in the confirmation, and grow with every new kind.
- **Pattern:** `MailKindHandler` is the strategy, `InvoiceHandler` and `LoadHandler` implement it, and
  `MailKindHandlers` picks one by kind.
- **Why it fits:** the kind is known only when the app runs, and the steps around it are always the same.
  The code that reads and saves a new kind, such as a customs document, is one new class. It also needs its
  value in `MailKind`, its fields in the form, and a migration for the allowed kinds.
- **Where:** [MailKindHandler.java](src/main/java/com/intermond/service/MailKindHandler.java), used by
  `MailSyncService` and `ConfirmationService`.

### Adapter: other systems behind our own interfaces

- **Problem:** the Claude SDK, Microsoft Graph and Zeron each have their own types and errors. Used directly,
  they would spread through the business logic, and every test would make paid calls.
- **Pattern:** `AiAnalyzer`, `MailClient`, `DriveClient`, `SubscriptionClient` and `ZeronGateway` say what we
  need. `ClaudeAnalyzer`, the `Graph...Client` classes and `MockZeronGateway` translate that to each system.
- **Why it fits:** changing the AI provider or connecting the real Zeron means one new class. Tests replace
  the interfaces with mocks.
- **Where:** [port](src/main/java/com/intermond/port) and
  [infrastructure](src/main/java/com/intermond/infrastructure).

## Troubleshooting

| Problem | Solution |
|---|---|
| `Port 8080 was already in use` | The app container is running: `docker compose stop web`. Do not kill the process on the port, as that stops Docker itself. |
| `Connection to localhost:5440 refused` | The database is off: start Docker Desktop, then `docker compose up -d db`. |
| Sign-in fails with `AADSTS50011` | The redirect URI for this port is missing in Entra (see [Setup](#setup)). |
| New emails do not appear on port 30080 | Sign out and in again. The tunnel gets a new address when it restarts. On port 8080, mail is read at sign-in. |
| The deploy job stays queued | The runner is off: start `actions-runner\run.cmd`. |
| Pod shows `CreateContainerConfigError` | The Secret is missing: create it as in [Kubernetes](#kubernetes). |
| Style or script changes do not show | Reload with `Ctrl+F5`. |

Ideas for later are in [todos.txt](todos.txt).
