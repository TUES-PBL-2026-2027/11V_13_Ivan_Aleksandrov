# Development

Setup and running are in the [README](../README.md). The commands are for Windows PowerShell, run from the
repository root.

## Tests

Docker must be running, as some tests start a real PostgreSQL. No test calls Microsoft or Claude, so they
need no keys and cost nothing.

| Task | Command |
|---|---|
| All tests | `.\mvnw.cmd test` |
| One test class | `.\mvnw.cmd test "-Dtest=TodoSyncServiceTest"` |
| Only the fast tests, without Docker | `.\mvnw.cmd test "-Dtest=*ServiceTest,*CoordinatorTest,Graph*Test,Claude*Test"` |
| Build the jar, tests included | `.\mvnw.cmd verify` |

## Demo mode

```powershell
.\mvnw.cmd spring-boot:test-run
```

The real app on http://localhost:8081 with an invented mailbox, drive and AI, already signed in. It needs
Docker, but no `.env`. Changed templates and styles show on reload. The code is in
[src/test/java/com/intermond/demo](../src/test/java/com/intermond/demo), so it is never part of the built app.

## Docker and database

| Task | Command |
|---|---|
| Start only the database | `docker compose up -d db` |
| Stop the app started with Maven | `Ctrl+C` |
| Show the containers | `docker compose ps` |
| Follow the app's log | `docker compose logs -f web` |
| Stop the app container, keep the database | `docker compose stop web` |
| Stop everything, keep the data | `docker compose down` |
| Stop everything and **delete the data** | `docker compose down -v` |
| Open the database | `docker compose exec db sh -c 'psql -U $POSTGRES_USER -d $POSTGRES_DB'` |
| Check that the app is healthy | `curl.exe http://localhost:8080/actuator/health` |

Kubernetes commands are in [deployment.md](deployment.md).

## Troubleshooting

| Problem | Solution |
|---|---|
| `Port 8080 was already in use` | The app container is running: `docker compose stop web`. Do not kill the process on the port, as that stops Docker itself. |
| `Connection to localhost:5440 refused` | The database is off: start Docker Desktop, then `docker compose up -d db`. |
| Sign-in fails with `AADSTS50011` | The redirect URI for this port is missing in Entra (see [Setup](../README.md#setup-with-your-own-accounts)). |
| New emails do not appear on port 30080 | Sign out and in again. The tunnel gets a new address when it restarts. On port 8080, mail is read at sign-in. |
| The deploy job stays queued | The runner is off: start `actions-runner\run.cmd`. |
| Pod shows `CreateContainerConfigError` | The Secret is missing: create it as in [Kubernetes](deployment.md#kubernetes). |
| Style or script changes do not show | Reload with `Ctrl+F5`. |

Ideas for later are in [todos.txt](todos.txt).
