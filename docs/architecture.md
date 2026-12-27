# Architecture

## Use cases

1. **Read the inbox.** Sign in with Microsoft; new emails are classified as invoice, load or unrelated.
2. **Confirm data.** Check the company, amount or route the AI read from an email, correct it and save it.
3. **Work through the to-dos.** Unanswered business emails, most urgent first, with a drafted reply.
   A to-do closes by itself once you answer.
4. **Browse files.** New OneDrive files get a type and a short summary.
5. **Find loads and trucks.** For each free truck the app looks for loads on the boards, and for each open load
   it looks for trucks. The AI marks the good offers and says why. OK on an offer shows the contact and drafts
   an email.
6. **Keep prices under control.** An email with a price is sent only after a client-admin sets a target price. The
   app suggests one, calculated from similar offers. An
   agreed price too far from the target waits for a client-admin.
7. **Edit loads and trucks** with a form, or in your own words that the AI turns into a filled-in form.
8. **Browse Zeron reports** (sample data for now) and **ask the AI chat**.
9. **Give out rights.** The app-manager makes accounts client-admins in the App manager menu. Everyone else is an
   employee. One installation serves one client.

## Layers

Dependencies point one way. The business logic knows only interfaces, so the database, the AI provider or
the mail service can be replaced without changing it.

```mermaid
flowchart TD
    web["<b>web</b><br>pages, forms, webhook endpoint"] --> service["<b>service</b><br>business logic"]
    service --> repository["<b>repository</b><br>interfaces to the data"]
    service --> port["<b>port</b><br>interfaces to other systems"]
    web -->|Zeron menu| port
    infrastructure["<b>infrastructure</b><br>Claude, Graph, Zeron and load board clients"] -.->|implements| port
    repository --> db[(PostgreSQL)]
    infrastructure --> ext([Claude API, Microsoft Graph])
```

| Package | Job |
|---|---|
| [web](../src/main/java/com/intermond/web) | Turns requests into calls to services. No business rules, no SQL. |
| [service](../src/main/java/com/intermond/service) | Syncs, to-dos, confirmations, subscriptions, chat limit, matching, deals and price rules. |
| [port](../src/main/java/com/intermond/port) | What we need from the AI, mailbox, drive, Zeron and load boards, as interfaces. |
| [infrastructure](../src/main/java/com/intermond/infrastructure) | The only code that talks to those systems. |
| [repository](../src/main/java/com/intermond/repository) | Spring Data interfaces with only the methods we use. |
| [domain](../src/main/java/com/intermond/domain) | Entities and values, used by all layers. |
| [config](../src/main/java/com/intermond/config) | Security, scheduling, the Claude client. |

**How an email becomes a to-do:** Microsoft calls the webhook. `ChangeNotificationService` checks the shared
secret and collects bursts for 7 seconds. `SyncCoordinator` starts a sync in the background, one at a time per
user. `MailSyncService` analyses only new or changed emails, and `TodoSyncService` updates the to-dos.

The tables are created by [Flyway migrations](../src/main/resources/db/migration). The design is in
[intermond-database.pdf](intermond-database.pdf), without the tables `loads`, `trucks`, `offers`,
`deals` and `finds`.

**How the two agents work:** every 15 minutes, or on the button, `OfferScout` lets `MatchService` ask every
`LoadBoard` and drop what does not fit by weight, date and distance. The AI judges only offers it has not seen, and
the result is stored as a `Find`. `PriceAgent` then searches for offers similar to each good one, `PriceAdvisor`
calculates a price from their price per km, and the AI explains it. `AiBudget` allows 200 AI requests a day. The
rules and numbers are in the [plan](plans/offer-agents.md).

**How an offer becomes a deal:** `DealService` starts the deal, sends the email and applies the price rules. The rules
are plain methods of [Deal](../src/main/java/com/intermond/domain/Deal.java). `Prices` finds prices in an email
by fixed rules, not with AI. It is a safety net: a bare number such as "1600 is fine" is not recognised.

## Design patterns

### Strategy: one handler per kind of email

- **Problem:** invoices and loads have different fields to read and save. An `if` for each kind would be
  repeated in the sync and in the confirmation, and grow with every new kind.
- **Pattern:** `MailKindHandler` is the strategy, `InvoiceHandler` and `LoadHandler` implement it, and
  `MailKindHandlers` picks one by kind.
- **Why it fits:** the kind is known only when the app runs, and the steps around it are always the same.
  The code that reads and saves a new kind, such as a customs document, is one new class. It also needs its
  value in `MailKind`, its fields in the form, and a migration for the allowed kinds.
- **Where:** [MailKindHandler.java](../src/main/java/com/intermond/service/MailKindHandler.java), used by
  `MailSyncService` and `ConfirmationService`.

### Adapter: other systems behind our own interfaces

- **Problem:** the Claude SDK, Microsoft Graph and Zeron each have their own types and errors. Used directly,
  they would spread through the business logic, and every test would make paid calls.
- **Pattern:** `AiAnalyzer`, `MailClient`, `DriveClient`, `SubscriptionClient`, `ZeronGateway` and `LoadBoard` say
  what we need. `ClaudeAnalyzer`, the `Graph...Client` classes, `MockZeronGateway` and `SampleBoard` translate that
  to each system. The board offers are invented until we have contracts with the boards.
- **Why it fits:** changing the AI provider or connecting the real Zeron means one new class. Tests replace
  the interfaces with mocks.
- **Where:** [port](../src/main/java/com/intermond/port) and
  [infrastructure](../src/main/java/com/intermond/infrastructure).

