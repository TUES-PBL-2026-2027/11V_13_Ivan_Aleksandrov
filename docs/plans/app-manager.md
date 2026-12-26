# Plan: roles and the app-manager menu

Status: built and tested on 2026-12-26. Written for subagents: each work package below owns its files, and no file
has two owners. The contracts are exact. If one cannot work, stop and report it, do not invent another.

## What it does

1. Every account has one role: **employee**, **client-admin** or **app-manager**.
2. A client-admin does what a manager did: sets target prices, approves or rejects deals, changes the allowed price
   difference. An app-manager can do all of that too.
3. Only an app-manager sees the menu **App manager**: a list of the accounts, where they choose each account's role.

## Decisions

| Topic | Decision |
|---|---|
| Clients | One client per installation. All accounts of a site share its data. A second client gets their own site. (user) |
| Client-admin | The old "manager", renamed, but it cannot give roles. (user) |
| First app-manager | The first user of a site; on an existing site, the manager with the lowest id. An app-manager can make others app-managers. (user) |
| At least one app-manager | Nobody changes their own role, so the app-manager who acts remains. Only two who demote each other at the same moment could leave none; then SQL repairs it. (assumption) |
| App-manager rights | Includes everything a client-admin can do, as they are ordered roles. (assumption) |
| New accounts | Appear in the list after their first sign-in, as employees. Inviting is done in Entra. (assumption) |
| Old column | `users.manager` stays in the database, unused. A deploy that goes back to the previous version needs it. It keeps the rights from before V6, so after going back by hand, check the managers. (assumption) |

## Rules for every subagent

As in [speditor.md](speditor.md), section "Rules for every subagent".

## Contracts

### Package A: roles in the database and the services (first, alone)

- `src/main/resources/db/migration/V6__roles.sql`: add `users.role TEXT NOT NULL DEFAULT 'employee'` with a CHECK for
  `employee, client_admin, app_manager`; `manager = TRUE` becomes `client_admin`; then the *manager* with the lowest id becomes
  `app_manager` (`WHERE id = (SELECT min(id) FROM users WHERE manager)`). A comment says why `manager` is kept.
- `src/main/java/com/intermond/domain/Role.java`: enum `EMPLOYEE("Employee"), CLIENT_ADMIN("Client-admin"),
  APP_MANAGER("App-manager")`, in this order; `String label()`; `boolean includes(Role other)` (same or lower role);
  nested `DbConverter` as in `LoadStatus`.
- `domain/User.java`: replace `manager`, `isManager`, `setManager` with `Role role = Role.EMPLOYEE`, `Role getRole()`,
  `void setRole(Role role)`.
- `repository/UserRepository.java`: remove `countByManagerTrue`. Nothing else.
- `service/UserService.java`: `recordSignIn` gives the first user `APP_MANAGER`. Replace `isManager` and `requireManager` with
  `boolean has(String entraOid, Role role)` (false for an unknown user) and `void require(String entraOid, Role role)`, which
  throws `RefusedException("Only a client-admin can do this.")` or `("Only an app-manager can do this.")`.
- `service/TeamService.java`: `setTolerance` requires `CLIENT_ADMIN`. Replace `setManager` with
  `@Transactional void setRole(String entraOid, int userId, Role role)`: requires `APP_MANAGER`; unknown id:
  `NotFoundException`; own account: `RefusedException("Another app-manager must change your role.")`.
  New `List<User> accounts(String entraOid)`: requires `APP_MANAGER`, then the same as `all()`.
- `domain/Deal.java`: only the Javadoc "a manager approved" becomes "a client-admin approved". Update the comments that mention
  managers in the classes of this package too.
- `service/DealService.java`, `service/FleetService.java`: `requireManager(x)` becomes `require(x, Role.CLIENT_ADMIN)`; the text
  "A manager must set the target price first." becomes "A client-admin must set the target price first.".

### Package B: pages (after A)

- `web/FrameAdvice.java`: replace the attribute `manager` with `clientAdmin` (`has(…, CLIENT_ADMIN)`) and `appManager`
  (`has(…, APP_MANAGER)`).
- `web/TeamController.java`: remove `POST /team/{id}/manager`. The rest stays.
- `web/AppManagerController.java`: `GET /app-manager` (model `users` from `accounts(user)`, `roles` = `Role.values()`, view
  `app_manager`); `POST /app-manager/{id}/role` with `@RequestParam Role role`, calls `setRole`, redirects to `/app-manager`.
- `templates/app_manager.html`: `frame('app-manager', …)`, heading "Accounts", the sentence "People appear here after they
  sign in once.", and a list like the one in `team.html`: name, role label as a tag, and a form with a `select` named `role`
  (current role selected, `aria-label` "Role of <name>") and a button "Save". Under it, one line for each role that says
  what it may do. Options: `<option th:each="r : ${roles}" th:value="${r.name()}" th:text="${r.label()}"
  th:selected="${person.role == r}">`.
- `templates/team.html`: the list shows each name and, except for employees, the role label as a tag:
  `th:if="${person.role.name() != 'EMPLOYEE'}" th:text="${person.role.label()}"`. No buttons. The tolerance
  form is shown for `clientAdmin`.
- `templates/frame.html`: tab Team for `clientAdmin`; after it a tab "App manager" to `/app-manager` for `appManager`.
- `templates/deal.html`, `load_form.html`, `speditor.html`: `manager` becomes `clientAdmin` in conditions, and "manager" in the
  texts becomes "client-admin" ("Waiting for a client-admin").

### Package C: tests (after A, at the same time as B)

- `src/test/java/com/intermond/web/SpeditorFlowTest.java`: `oid-boss` gets `CLIENT_ADMIN`, `oid-ivan` `EMPLOYEE`; adapt texts and
  the test about managers: neither an employee nor a client-admin can open `/app-manager` or give a role (notice "Only an
  app-manager can do this.", redirect to `/speditor`); an app-manager can do both; the page lists the accounts.
- `src/test/java/com/intermond/service/TeamServiceTest.java` (new, Mockito): first user is app-manager and the second an
  employee (`recordSignIn`); an app-manager gives a role; own role is refused; a client-admin cannot give roles but can set the
  tolerance; an app-manager can set the tolerance; an unknown account has no role.
- `src/test/java/com/intermond/repository/RepositoryTest.java`: one new test, like the existing one that migrates in steps, but in its own
  schema (`currentSchema=upgrade_roles`): migrate to target 5, insert a non-manager, a manager, a second manager; migrate to
  target 6; they are `employee`, `app_manager`, `client_admin`.

The lead updates `docs/`, builds, runs all tests and checks the pages.
