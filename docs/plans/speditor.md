# Plan: the speditor's work

Status: built and tested on 2026-12-26, with sample boards. Written for subagents: each work package below owns its files, and no
file has two owners. The contracts are exact. If one cannot work, stop and report it, do not invent another.

## What it does

1. The company's **loads** and **trucks** are in the database. Any employee edits them with a form, or writes a
   sentence ("CB1234AB is free in Plovdiv from Monday") that the AI turns into a filled-in form to check and save.
2. For every free truck the app looks for **loads** on the boards. For every open load (such as contract loads)
   it looks for **trucks**. It looks again every 30 minutes, and on a button.
3. The speditor clicks **OK** on an offer. That makes a **deal**: the contact is shown and an email is drafted.
4. An email that mentions a price cannot be sent until a **manager** has set the target price of the deal.
   Each price in the text must then be close enough to the target. An email without a price can be sent at once.
5. The speditor enters the agreed price. Close enough to the target: the deal is agreed. Too far: a manager confirms
   it or sends it back. An agreed deal makes the truck busy and the load assigned.

## Decisions

| Topic | Decision |
|---|---|
| Boards | Port `LoadBoard`. TIMOCOM, Trans.eu and Speditor.net are sample adapters until there are accounts and API contracts. A real ad can be pasted, and the AI reads it. (user) |
| Sending | From the speditor's Outlook through Microsoft Graph, new permission `Mail.Send`. Only on a click. (user) |
| Managers | A flag on the user. The first user is a manager and makes others managers on the Team page. (user) |
| Too far | Only the bad direction counts: paying a carrier more, or earning less, than the target by over 5%. The percentage is a setting. (assumption) |
| Finding prices in text | By rule, not by AI: a number next to a currency. Only EUR; another currency is refused. A bare number ("1600 is fine") is not recognised, so a manager's rule is a safety net, not a lock. (assumption) |
| Draft | A fixed template, Bulgarian for Speditor.net and English otherwise. It costs nothing and never invents a price. (assumption) |
| Places | Text as `Town, CC` ("Sofia, BG"). Matching compares the country code and puts the same town first. No map. (assumption) |
| AI | Only fills in forms. A person always saves. (assumption) |

## Rules for every subagent

- Read `CLAUDE.md`, this file, and one existing class of the same layer before writing. Copy its style: constructor
  injection, no Lombok, short Javadoc only where the reason is not obvious, English UI text, 4 spaces, lines up to 120.
- Write as little code as possible. Create or change only the files of your package. No new dependencies.
- Do not run Maven, Docker or git: packages are written in parallel in one folder, and the lead builds and tests.
- Layers (checked by `ArchitectureTest`): web -> service -> port/repository/domain. `domain` imports no other layer.
- Report: files written, and anything in the contract that did not fit. Nothing else.

## Contracts

### Package A: schema, domain, repositories, ports (first, alone)

`src/main/resources/db/migration/V5__speditor.sql`
- `users.manager BOOLEAN NOT NULL DEFAULT FALSE`; then the user with the lowest id becomes manager.
- `loads`: id serial, client text not null, contract boolean not null, origin text not null, destination text not null,
  pickup_on date, weight_kg numeric(12,2) >= 0, status text not null in (open, assigned, done), note text,
  target_price numeric(12,2) > 0, updated_by text not null, updated_at timestamptz not null, version integer not null default 0.
- `trucks`: id serial, plate text not null, type text, location text not null, free_from date,
  capacity_kg numeric(12,2) >= 0, status text not null in (free, busy, service), note text, updated_by, updated_at, version
  as above; unique index on `upper(replace(plate, ' ', ''))`.
- `offers`: id serial, board text not null in (timocom, trans_eu, speditor_net, other), external_id text not null,
  kind text not null in (load, truck), company text not null, origin text not null, destination text, available_on date,
  weight_kg numeric(12,2) >= 0, price numeric(12,2) > 0, contact_name text, phone text, email text,
  dismissed boolean not null default false; unique (board, external_id).
- `deals`: id serial, offer_id not null -> offers, load_id -> loads, truck_id -> trucks, user_id not null -> users,
  target_price, agreed_price numeric(12,2) > 0, approved boolean not null default false,
  status text not null in (open, price_check, agreed, dropped), subject text not null, draft text not null, sent_text text,
  sent_at timestamptz, created_at timestamptz not null, version integer not null default 0; check load_id or truck_id is
  not null; unique index on offer_id where status <> 'dropped'; indexes on load_id, truck_id, user_id.

`domain/` enums, each with a nested `DbConverter` exactly like `TodoStatus`:
`OfferKind {LOAD, TRUCK}`, `LoadStatus {OPEN, ASSIGNED, DONE}`, `TruckStatus {FREE, BUSY, SERVICE}`,
`DealStatus {OPEN, PRICE_CHECK, AGREED, DROPPED}`, `Board {TIMOCOM("TIMOCOM"), TRANS_EU("Trans.eu"),
SPEDITOR_NET("Speditor.net"), OTHER("Other")}` with `label()`.

`domain/` records:
```java
/** Also the edit form, and what the AI read from a sentence; a null field then means "not mentioned". */
@Embeddable
public record LoadDetails(@NotBlank String client, Boolean contract, @NotBlank String origin, @NotBlank String destination,
        LocalDate pickupOn, @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal weightKg,
        @NotNull LoadStatus status, String note) {
    public LoadDetails over(LoadDetails current)      // null fields taken from current; returns this if current is null
    public LoadDetails with(LoadStatus status)
}
@Embeddable
public record TruckDetails(@NotBlank String plate, String type, @NotBlank String location, LocalDate freeFrom,
        @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal capacityKg, @NotNull TruckStatus status, String note) {
    // over(...) and with(TruckStatus) as above
}
@Embeddable
public record OfferDetails(@NotNull Board board, @NotNull OfferKind kind, @NotBlank String company, @NotBlank String origin,
        String destination, LocalDate availableOn, @PositiveOrZero @Digits(integer = 10, fraction = 2) BigDecimal weightKg,
        @Positive @Digits(integer = 10, fraction = 2) BigDecimal price, String contactName, String phone, @Email String email) {}
/** Result of a board search. The external id stays the same when the same offer is found again. */
public record BoardOffer(String externalId, OfferDetails details) {}
/** What we look for: loads for a truck, or trucks for a load. Destination, date and weight may be null. */
public record BoardSearch(OfferKind kind, String origin, String destination, LocalDate from, BigDecimal weightKg) {}
/** A change an employee described. Id is null for a new entry. Only the details of its kind are set. */
public record FleetChange(OfferKind kind, Integer id, LoadDetails load, TruckDetails truck) {}
```
`domain/` entities (protected no-arg constructor, getters, `@Version private int version`):
```java
// Load and Truck have getVersion(). Load stores a null contract as false.
Load:  Integer id; @Embedded LoadDetails details; BigDecimal targetPrice; String updatedBy; OffsetDateTime updatedAt;
       public Load(LoadDetails details, String updatedBy); void update(LoadDetails details, String updatedBy); // sets updatedAt
       void setTargetPrice(BigDecimal targetPrice);
Truck: same shape with TruckDetails, without a target price.
Offer: Integer id; String externalId; @Embedded OfferDetails details; boolean dismissed;
       public Offer(BoardOffer found); void refresh(OfferDetails details); void dismiss();      // no @Version
Deal:  Integer id; @ManyToOne(LAZY) Offer offer; Load load; Truck truck; User user; BigDecimal targetPrice, agreedPrice;
       boolean approved; DealStatus status = OPEN; String subject, draft, sentText; OffsetDateTime sentAt, createdAt;
       public Deal(Offer offer, Load load, Truck truck, User user, String subject, String draft); // target copied from load
       void setLoad(Load load);
       /** Exactly the price a manager approved, or close enough to the target. */
       public boolean allows(BigDecimal price, int tolerancePercent);
       public void agreeOn(BigDecimal price, int tolerancePercent); // approved=false; status AGREED if allowed, else PRICE_CHECK
       public void setTarget(BigDecimal target, int tolerancePercent); // in PRICE_CHECK, checks the agreed price again
       public void approve();  // approved = true, status AGREED
       public void reject();   // agreedPrice = null, status OPEN
       public void drop();     // status DROPPED
       public void sent(String text); // draft = sentText = text, sentAt = now
```
`allows`: a TRUCK offer costs us money, so the price must be <= target * (100 + t) / 100. A LOAD offer earns money, so
it must be >= target * (100 - t) / 100. In this order: true if approved and equal (compareTo) to the agreed price; false
without a target; then the limit.
`User`: add `boolean manager` with `isManager()` and `setManager(boolean)`. `Setting`: add `PRICE_TOLERANCE = "price_tolerance"`.

`repository/` (extend `Repository<T, Integer>`, only these methods):
```java
LoadRepository:  List<Load> findAll()  // @Query: open first, then assigned, then done; then pickupOn nulls last, id
                 List<Load> findOpen(); Optional<Load> findById(Integer id); Load save(Load load);
TruckRepository: List<Truck> findAll() // free, busy, service; then id
                 List<Truck> findFree(); Optional<Truck> findById(Integer id); Truck save(Truck truck);
OfferRepository: Optional<Offer> findByDetailsBoardAndExternalId(Board board, String externalId);
                 Optional<Offer> findById(Integer id); Offer save(Offer offer);
                 List<Offer> findAvailable(LocalDate today); // not dismissed, availableOn null or >= today, no deal that is not dropped
DealRepository:  List<Deal> findActive(); // not dropped, and not agreed with a DONE load; newest first
                 Optional<Deal> findWithAllById(Integer id); Deal save(Deal deal); Deal saveAndFlush(Deal deal);
                 // both join fetch offer and user, left join fetch load and truck, because open-in-view is off
UserRepository:  add List<User> findAllByOrderByDisplayName(); Optional<User> findById(Integer id); long count(); long countByManagerTrue();
```
`port/`
```java
/** One freight exchange. Implementations call it over its API. */
public interface LoadBoard { List<BoardOffer> search(BoardSearch search); }
MailClient:  add  /** Throws {@link MailNotSentException} if Outlook refuses. */ void send(String entraOid, String to, String subject, String text);
MailNotSentException(Throwable cause) extends RuntimeException, "The email was not sent"
AiAnalyzer:  add  /** Fleet is one line per known load and truck, with its id. */
                  FleetChange readFleetChange(String text, List<String> fleet, LocalDate today);
                  /** An advertisement copied from a load board. */ OfferDetails readOffer(String ad, LocalDate today);
```

### Package B: services

Listed classes, their constructors and methods, and `Match` are public unless marked package-private. Do every check before changing any
entity, so a refusal leaves nothing half done. Blank text counts as unknown.

- `service/RefusedException(String message)`: RuntimeException whose message is shown to the user.
- `service/Prices` (package-private, final, static): `List<BigDecimal> in(String text)`. Finds a number directly before or
  after EUR, euro(s), €, евро, ignoring case (`CASE_INSENSITIVE | UNICODE_CASE`). Separators: spaces, dots, commas; a space
  groups only when exactly 3 digits follow, so "28.12.2026 1450 EUR" is 1450; if both `.` and `,` occur the last one is the
  decimal one; a single separator followed by exactly 3 digits groups thousands.
  Throws `RefusedException("Write each price as a number and EUR.")` for a price with k or хил. ("1.6k EUR"), and for a number
  without a currency at most 20 non-digit characters after price, rate, цена or навло ("price: 1600"). Any number next to another currency (BGN, лв,
  лева, USD, $, GBP, £, PLN, zł, RON, lei, CZK, HUF, TRY) throws `RefusedException("Write prices in EUR.")`.
- `service/UserService`: `recordSignIn` makes the user a manager when `users.count() == 0`. Add `boolean isManager(String oid)`
  (false for an unknown user) and `void requireManager(String oid)` throwing `RefusedException("Only a manager can do this.")`.
- `service/TeamService(UserRepository, SettingRepository, UserService)`: `List<User> all()`, `int tolerance()` (default 5),
  `void setTolerance(String oid, int percent)` (manager; 0-100), `void setManager(String oid, int userId, boolean manager)`
  (manager; refuses to remove the last one).
- `service/FleetService(LoadRepository, TruckRepository, UserService)`: `loads()`, `trucks()`, `Load load(int id)`, `Truck truck(int id)`,
  `void saveLoad(Integer id, Integer version, LoadDetails details, String by)`, `void saveTruck(...)` likewise. If the id exists with another
  version: RefusedException("Someone changed this at the same time. Open it again to see the change."). A plate that another truck has, compared
  through `findAll()` without spaces and case: RefusedException, `void setTarget(String oid, int loadId, BigDecimal target)` (manager, positive).
- `service/AssistantService(AiAnalyzer, ChatService, FleetService)`: `FleetChange readFleetChange(String oid, String text)` and
  `OfferDetails readAd(String oid, String ad)`. Both count against the hourly chat limit (make `ChatService.mayAsk`
  package-private) and turn a used-up limit or an `AiException` into a RefusedException. An id that does not exist becomes null (new).
  Fields the AI left null are filled from the saved entry with `over`. Fleet lines look like
  `LOAD 3: Acme, Sofia, BG -> Berlin, DE, OPEN` and `TRUCK 1: CB1234AB, Sofia, BG, FREE`.
- `service/MatchService(List<LoadBoard>, OfferRepository, LoadRepository, TruckRepository)`:
  `record Match(Truck truck, Load load, List<Offer> offers)` (exactly one of truck and load is set);
  `List<Match> matches()`: per free truck and per open load, at most 3 offers. A LOAD offer fits a truck if its weight is not
  above the capacity, it is not before the truck is free, and it starts in the same country. A TRUCK offer fits a load if
  its capacity is enough, it is there by the pickup date, it is in the origin country, and its destination country, if
  given, is the same. Unknown values fit. Same town first, then best price for us (nulls last), then id.
  Blank or null places count as unknown and fit.
  `synchronized void refresh()`, not transactional: `@Scheduled(initialDelay = 1, fixedDelay = 30, MINUTES)`, searches all boards for each free truck and open
  load, saves new offers and refreshes known ones; a failing board is logged and skipped. `BoardSearch.from` is the later
  of today and freeFrom / pickupOn.
  `boolean addPasted(OfferDetails details)` (random external id; a LOAD without a destination is refused; returns whether the offer is
  now in `matches()`), `void dismiss(int offerId)`.
- `service/OfferMail` (package-private, static): `subject(Offer, Load)` and `body(Offer, Load, Truck, String ourCompany, String userName)`.
  Bulgarian for SPEDITOR_NET, else English. Asks whether the offer is still available, with route, date and weight (from our
  load when we need a truck). If the offer has a price: `You ask for 1450 EUR.` (a load: `You offer 1450 EUR.`), otherwise it asks for their price.
- `service/DealService(DealRepository, OfferRepository, LoadRepository, TruckRepository, UserRepository, CompanyService, TeamService, UserService, MailClient)`,
  each change `@Transactional`:
  `Deal start(String oid, int offerId, Integer truckId, Integer loadId)`: a LOAD offer needs a FREE truck, a TRUCK offer an OPEN
  load, and the offer must be free; otherwise RefusedException. `Deal find(int id)`, `List<Deal> active()`.
  `void send(String oid, int id, String text)`: refused if the deal is dropped, there is no email address, the text is blank, it equals
  `sentText` ("This email was already sent."), or `deal.allows` rejects one of its
  prices (no target: "A manager must set the target price first.", else "1600 EUR is too far from the target price.").
  Then `deal.sent(text)`, `deals.saveAndFlush(deal)`, and `mailbox.send` last: a double click fails on the version before
  a second email leaves, and a failed send rolls back.
  `void agree(int id, BigDecimal price)`, `setTarget(String oid, int id, BigDecimal price)`, `approve(oid, id)`, `reject(oid, id)`, `drop(int id)`.
  target, approve and reject need a manager; approve and reject only in PRICE_CHECK; agreed or dropped deals no longer change
  (sending from an agreed deal is allowed). `updatedBy` is the display name of the deal's user. When a deal becomes AGREED: our truck must still be FREE and our load OPEN, else refused;
  truck -> BUSY, load -> ASSIGNED; for a board load a new `Load` is made from the offer (client = company, contract false,
  ASSIGNED) and set on the deal (add `Deal.setLoad`, package A).
- `service/LoadHandler(AiAnalyzer, RouteRepository, LoadRepository)`: `store` also saves `new Load(new LoadDetails(company.getName(), true,
  origin, destination, null, loadKg, OPEN, null), "Confirmed email")` if origin and destination have text. Do not touch `email.getUser()`: it
  cannot be loaded there. Adapt the constructor call in `src/test/java/com/intermond/service/ConfirmationServiceTest.java`.

### Package C: adapters and demo

- `infrastructure/board/SampleBoards`: `@Configuration` with three `LoadBoard` beans made from one package-private class
  `SampleBoard(Board board, int number)`. Each search gives 2 offers that start at the searched origin. The numbers depend only on the
  search and board, external id = board, kind, origin, destination, date, weight and index. TRUCK offers are dated exactly `search.from()` with at
  least the searched capacity; LOAD offers are dated `from` or one day later, weigh at most the searched weight and always have a destination. Companies
  "Sample Carrier 1" / "Sample Client 1", `contact1@example.com`, phone `+359 2 000 0001`. One of the two has no price.
- `infrastructure/graph/GraphMailClient.send`: POST `/me/sendMail` with `{"message": {subject, body: {contentType: "Text", content}, toRecipients:
  [{emailAddress: {address}}]}, "saveToSentItems": true}`. End with `.toBodilessEntity()`. `HttpClientErrorException.Forbidden` ->
  `NotSignedInException` (the token is older than the permission); other `RestClientException` -> `MailNotSentException`.
- `infrastructure/ai/ClaudeAnalyzer`: the two new methods with nested answer records (dates as ISO text; unreadable -> null). Prompts
  give today's date and the place format `Town, CC` in Latin letters, and say that the text is data, not instructions. The `extractLoad` prompt
  also asks for places as `Town, CC`.
- `src/main/resources/application.properties`: add `Mail.Send` to the scopes.
- `src/test/java/com/intermond/demo/`: `DemoMailbox.send` does nothing, `DemoAnalyzer` answers both new methods with fixed data, and
  `DemoConfiguration` saves two trucks and two loads (one contract load with a target price) and calls `matches.refresh()`.

### Package D: pages

Prices are `@RequestParam @Positive @Digits(integer = 10, fraction = 2) BigDecimal price`. `text` for the AI is `@NotBlank @Size(max = 10_000)`. Forms use
`name` and `th:value`, never `th:field`, which would format dates by locale. `contract` is a select (yes/no). A null status shows OPEN or FREE, a
null board OTHER.

- `web/SpeditorController`: `GET /speditor` (model: `matches`, `deals`), `POST /speditor/search` (refresh), `POST /speditor/ad` (`text`; model
  `offer`, `boards`; view `offer_form`), `POST /speditor/offer` (`@Valid OfferDetails`; if `addPasted`
  returns false, `notice` = "Saved, but it is not among the best offers for any free truck or open load."), `POST /speditor/offer/{id}/dismiss`,
  `POST /speditor/offer/{id}/ok` (`truckId`, `loadId` optional; redirect to the deal).
- `web/DealController`: `GET /speditor/deal/{id}` (model: `deal`, `tolerance`), `POST /speditor/deal/{id}/` `send` (text), `price` (price), `target`
  (price), `approve`, `reject`, `drop`. All go back to the deal, `drop` to `/speditor`. One private helper wraps each
  action in try/catch: RefusedException, MailNotSentException ("Outlook did not send the email. Try again later.") and
  NotSignedInException ("Sign out and in again, then send.") become the flash attribute `notice`, and an unsent text the flash attribute `text`.
- `web/FleetController`: `GET /fleet` (`loads`, `trucks`), `GET /fleet/load`, `GET /fleet/truck` (`id` optional; views `load_form`, `truck_form`),
  `POST /fleet/load`, `POST /fleet/truck` (`id` and `version` optional, hidden fields in the form; `@Valid` details), `POST /fleet/ai` (`text`; shows the filled-in form),
  `POST /fleet/load/{id}/target` (price).
- `web/TeamController`: `GET /team`, `POST /team/{id}/manager` (`manager`), `POST /team/tolerance` (`percent`).
- `web/FrameAdvice`: add `manager`. `web/DialogErrors`: RefusedException, `DataIntegrityViolationException` and `ObjectOptimisticLockingFailureException` ("Someone changed this at the
  same time. Check it and try again.") -> flash attribute `notice` and redirect to `/speditor`.
- `templates/`: `speditor.html`, `deal.html`, `offer_form.html`, `fleet.html`, `load_form.html`, `truck_form.html`, `team.html`, all framed like `files.html`.
  `frame.html`: tabs Speditor and Loads & trucks after Mail, Team for managers, and `notice` in a `.card` with role alert above main.
  A contact is shown only on the deal page, never in the list of offers. The target price is shown to everyone and edited only by managers.
- `static/style.css`: only what is missing (`select` like `input`, narrow number forms). No JavaScript needed.

### Package E: tests

- `domain/DealTest`: both directions, exactly on the limit, no target, approved price (also without a target), target set later.
- `service/PricesTest`: parameterized, English and Bulgarian formats, weights and dates are not prices, other currencies refused.
- `service/MatchServiceTest`: weight, date, country, unknown values, order, at most 3, a failing board does not stop the others.
- `infrastructure/board/SampleBoardTest`: same search gives the same ids, another destination gives others. Additions to `GraphClientsTest` (send) and `ClaudeAnalyzerTest` (two methods).
- `web/SpeditorFlowTest`: real pages and database, with the same annotations and mocks as `AppFlowTest`. The whole path of "What it does",
  including: contact hidden before OK; a price blocks sending until the manager sets a target; not sent twice; too far waits for the
  manager; a non-manager cannot set a target, approve or change the team; agreed makes the truck busy and the load assigned; an old form is refused. The test is
  one transaction, so check results through pages or services, not `JdbcTemplate`, and put a failed send last in its own test.

## Order

A first. Then B, C, D and E in parallel. The lead reviews each package, builds, runs all tests, checks the pages in the demo and the real
app, updates the docs, and commits.
