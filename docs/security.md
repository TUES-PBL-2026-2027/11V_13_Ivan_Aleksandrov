# Security

Two test classes attack the app, and every build runs them:

- [AnonymousAttackTest](../src/test/java/com/intermond/security/AnonymousAttackTest.java): what anyone on the internet can
  send, byte by byte to a real server.
- [SignedInAttackTest](../src/test/java/com/intermond/security/SignedInAttackTest.java): what an employee, or the sender
  of an email, can try.

```powershell
.\mvnw.cmd test "-Dtest=*AttackTest"
```

## What protects the app

| Attack | Protection |
|---|---|
| Opening pages without sign-in, or with tricks in the address | Everything except the login, static files, health and the Microsoft webhook needs a sign-in |
| Reading another user's mail, files or to-dos | Every query contains the signed-in user; other entries are "not found" |
| Taking rights | Roles are checked in the services at every request. Only an app-manager gives roles, never to themselves |
| Script in emails, ads, file names or AI answers | Templates escape all text, and the content security policy blocks inline and foreign scripts |
| SQL injection | Only JPA and bound parameters |
| Forms sent from other sites | CSRF tokens and `SameSite=Lax` cookies |
| Forged or stolen sign-ins | State, nonce and PKCE; a new session id after the sign-in |
| Forged Microsoft notifications | A shared secret, compared in constant time |
| Filling the memory | Size limits for forms, notifications and texts; numbers such as `1E999999999` are refused |
| Running up the AI bill | 20 requests per user and hour; 200 per day for the offer agents |
| Orders to the AI hidden in emails and files | The prompts call them data, and the AI only fills in what a person confirms |
| Avoiding the target price in an email | Prices are also found when written with invisible or special characters |
| Breaking out of the container | No root, no Linux capabilities, read-only files |

## Known limits

- Microsoft tokens are stored unencrypted in the database and so in its backups. Keep both private.
- Every employee can change the company name, and sees all loads, trucks, offers and deals.
- Everyone in the Entra tenant can sign in, as an employee.
- The repository is public and has a self-hosted runner. In GitHub, *Settings > Actions > General* must require approval
  for all external contributors; otherwise a pull request from a stranger could run commands on the runner's PC.

## Checked by hand on 2026-12-27

- 145 libraries against [osv.dev](https://osv.dev): no known vulnerability.
- The image with `docker scout cves`: only a Go program of the Ubuntu base image, which the app never starts.
- All commits: no key, password or token.
- The live site: only the ports 22, 80 and 443 are open, and only TLS 1.2 and 1.3 work.
