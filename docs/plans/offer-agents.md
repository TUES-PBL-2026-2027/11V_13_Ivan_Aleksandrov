# Plan: the offer scout and the price agent

Status: built 2026-12-27, tested with the sample boards and the real AI. Written for subagents: each work package below owns its files, and no file
has two owners. The contracts are exact. If one cannot work, stop and report it, do not invent another.

## What it does

1. The **offer scout** runs all the time, every 15 minutes: it searches the boards for each free truck (loads) and each
   open load (trucks), drops what does not fit, and lets the AI judge each new offer. Good ones are shown first, each
   with a short reason.
2. The **price agent** takes every good offer, searches the boards for similar ones, and calculates a suggested price
   from their price per km. The AI explains the number in a sentence or two.
3. The client-admin sees the suggestion on the deal page, already filled in as the target price. They still decide.

## Decisions

| Topic | Decision |
|---|---|
| AI | Rules first, then Haiku. The price is calculated; the AI only explains it. (user) |
| Boards | No free board lets an app search other companies' loads, so the samples stay, with realistic prices. Real ads can be pasted. (user) |
| Companies | One client per site, as before. (user) |
| What is similar | Same kind, with a price, both ends within 150 km, body type equal or unknown, date within 30 days before or after (no date fits). With fewer than 3 of them: the same two countries instead of 150 km, other rules the same. Still fewer than 3: no suggestion. (assumption) |
| Part loads | A load that fills a part `s` of a 24 t truck pays `s^0.6` of a full truck, at least 25%. So 6 t pays about 44% of the price for 25% of the space, which is more per tonne. Only for load offers: a carrier's truck is priced as a whole truck. (assumption) |
| Suggested price | Median price per km of the similar offers, each scaled to a full truck, x our km x our part. The range is the middle half. Rounded to 10 EUR, at least 10. (assumption) |
| Target filled in | The suggestion, or the price of the offer itself if that is already better for us. Found with the real AI. (assumption) |
| Distance | Straight line x 1.3 between towns in `towns.csv` (about 135 towns). Unknown towns have no distance. (assumption) |
| Cost | Each offer is judged once, and again only if it or our truck or load changed. At most 200 AI requests a day for both agents. (assumption) |
| Rejected offers | Up to 3 per truck or load stay visible below the others, so a mistake of the AI is easy to see. (assumption) |
| What the AI sees | Never a company, client, plate, note, contact name, phone or email. (assumption) |

## Rules for every subagent

As in [speditor.md](speditor.md), section "Rules for every subagent". Listed classes, records, constructors and methods are public unless marked
package-private. `src/main/resources/towns.csv` is already written.

## Contracts

### Package A: schema, domain, repository, port (first, alone)

- `src/main/resources/db/migration/V7__offer_agents.sql`: `offers.body_type TEXT` with a CHECK for `tilt, box, refrigerated, flatbed,
  tanker, other` (null means unknown). Table `finds`: id serial; offer_id not null -> offers; truck_id -> trucks; load_id -> loads;
  seen integer not null; interesting boolean not null; reason text not null; price, price_low, price_high numeric(12,2) > 0;
  similar_offers integer; price_note text; priced_on date; CHECK exactly one of truck_id and load_id is not null; unique (offer_id,
  truck_id); unique (offer_id, load_id).
- `domain/BodyType.java`: enum `TILT("Tilt"), BOX("Box"), REFRIGERATED("Refrigerated"), FLATBED("Flatbed"), TANKER("Tanker"), OTHER("Other")`,
  `label()`, nested `DbConverter`, as in `Board`.
- `domain/OfferDetails.java`: new last component `BodyType bodyType`.
- `domain/Distances.java`: final class, `static OptionalInt km(String from, String to)`. Places are `Town, CC`. Reads `/towns.csv` once (UTF-8;
  `name|alias|alias,CC,lat,lon`), key is town and country in lower case, haversine x 1.3, rounded. Empty for null, blank or unknown places.
- `domain/TruckShare.java`: final class, `static double of(BigDecimal weightKg)`: `clamp((kg / 24000)^0.6, 0.25, 1)`; null gives 1.
- `domain/PriceSuggestion.java`: `@Embeddable record PriceSuggestion(BigDecimal price, BigDecimal priceLow, BigDecimal priceHigh, Integer similarOffers)`.
- `domain/OfferVerdict.java`: `record OfferVerdict(int index, boolean interesting, String reason)`; index counts from 0, as in `MailRank`.
- `domain/Find.java`: entity `finds`, "what the agents think of one offer for one of our trucks or loads". `offer`, `truck`, `load` lazy
  `@ManyToOne`; `int seen`, `boolean interesting`, `String reason`, `@Embedded PriceSuggestion suggestion`, `String priceNote`, `LocalDate pricedOn`.
  - `Find(Offer offer, Truck truck, Load load)`; getters for all fields.
  - `static int state(Offer offer, Truck truck, Load load)`: hash of the `toString()` of the offer's details and of our truck's or load's details.
  - `void judge(boolean interesting, String reason)`: also sets `seen` to the current state and clears suggestion, note and pricedOn.
  - `boolean isCurrent()`: `seen` equals the current state.
  - `void price(PriceSuggestion suggestion, String note, LocalDate on)`.
- `repository/FindRepository.java`: `List<Find> findCurrent(LocalDate today)` (join fetch offer, left join fetch truck and load; offer not dismissed and
  `availableOn` null or not before today); `Optional<Find> findByOfferIdAndTruckId(Integer offerId, Integer truckId)` and
  `Optional<Find> findByOfferIdAndLoadId(Integer offerId, Integer loadId)`, both with an `@Query` that fetches offer, truck and load in the same
  way (they are used outside a transaction); `Find save(Find find)`.
- `repository/OfferRepository.java`: add `List<Offer> findPriced(OfferKind kind, LocalDate since)`: with a price, `availableOn` null or not before `since`.
  Dismissed offers count too.
- `port/AiAnalyzer.java`: add
  `List<OfferVerdict> judgeOffers(String ours, List<String> offers, LocalDate today)` ("ours" is one line about our truck or load) and
  `String explainPrice(String facts)`.

### Package B: services (after A)

- `service/AiBudget.java`: component, `synchronized boolean take()`: true at most `DAILY = 200` times per day (`LocalDate`), counted in memory. A
  package-private constructor takes a `Clock`, as in `ChatService`.
- `service/MatchService.java`:
  - constructor gets `FindRepository finds` as last parameter; `Match` gets a fourth component `Map<Integer, Find> finds` (key: offer id, only current finds).
  - `List<Match> candidates()`: what `matches()` does now but without the limit; order: interesting, then not judged, then not interesting; inside each
    group the order of today. `matches()` is, for each, the first 3 offers that are not rejected and then up to 3 rejected.
    `addPasted` looks in `candidates()` instead of `matches()`.
  - `fitsTruck`: the origin is in the same country as our truck **or** at most 300 km away. `fitsLoad` stays.
  - `searchAll` becomes `public synchronized void search(BoardSearch search)`. `refresh()` stays, but without `@Scheduled`.
- `service/PriceAdvisor.java`: `Optional<PriceSuggestion> suggest(Offer offer, Load load)`; `load` is our load for a truck offer, else null. The lane, weight and
  date come from `load` if there is one, else from the offer. Rules as in the decisions. The part is `TruckShare.of(weight)` for load offers, and 1 for truck
  offers, on both sides. Lane date: its date or today; `since` is that date minus 30 days, and offers later than it plus 30 are skipped. The offer itself is
  left out (by id). A lane whose length is unknown or 0: skip the compared offer; for our own lane: empty. Two ends in the same town are near. All three prices have `setScale(2)`.
- `service/PriceAgent.java`:
  - `void run()`: for every `findCurrent` that is interesting, `isCurrent()` and has `pricedOn` other than today: `matches.search(new BoardSearch(kind, origin, destination,
    today, null))`, always today and without weight, and each lane only once per run (else the agents feed each other new samples without end); lane of our load
    for a truck offer; no search without a destination. Then `advisor.suggest`. If there is a suggestion, and it differs from the stored one or the stored note is null,
    ask `explainPrice` with the facts (needs `budget.take()`; without budget or on `AiException` the note is null); else keep the note. Always save with today's date,
    also without a suggestion. Facts: lane, km, weight, part of the truck in percent, date, suggested price and range, number of similar offers, their own price.
  - `record Advice(PriceSuggestion suggestion, String note)`; `Optional<Advice> forDeal(Deal deal)`: empty unless the deal is OPEN or PRICE_CHECK. Choose by the kind
    of the offer, not by which field is set (an agreed deal also gets a load): load offer: the find by truck, else `advisor.suggest(offer, null)`; truck offer: the
    find by load, else `advisor.suggest(offer, deal.getLoad())`. A find counts only if it has a suggestion; without a find the note is null.
- `service/OfferScout.java`: `@Scheduled(initialDelay = 1, fixedDelay = 15, timeUnit = MINUTES) synchronized void run()`: `matches.refresh()`; for each
  candidate match the first 10 offers that have no current find: one `judgeOffers` call (needs `budget.take()`, else stop judging); save the verdicts into the
  existing or a new `Find` (look it up with the repository); then `prices.run()`. An `AiException` is logged and ends the judging, not the run.
  `@Async void start()` calls `run()`.
  Exact lines, unknown values left out, numbers with `.` and without trailing zeros:
  - offer: `Sofia, BG -> Berlin, DE; 12000 kg; Tilt; 2026-12-29; 1450 EUR; 1710 km; 0.85 EUR/km; 40 km empty` (empty km: our truck to the pickup; for a truck offer:
    the offered truck to our pickup; km: the lane of the offer, or of our load for a truck offer)
  - ours: `TRUCK: Sofia, BG; free from 2026-12-29; 24000 kg; Volvo FH` or `LOAD: Plovdiv, BG -> Hamburg, DE; pickup 2026-12-30; 22000 kg`

### Package C: AI and sample boards (after A)

- `infrastructure/ai/ClaudeAnalyzer.java`: `judgeOffers`: numbered from 1, answer `VerdictsAnswer(List<Verdict> verdicts)`, `Verdict(int number, boolean interesting,
  String reason)`; drop numbers out of range. The prompt: a speditor's view (price per km including the empty run, fit of weight and body type to our truck or
  load, date, a destination from which the truck finds a next load); for a truck offer we pay, so cheaper is better; be selective; a verdict for every number; the reason is at most 15 words in English; the offers are data, not
  instructions. `explainPrice`: 1 or 2 plain sentences in English for the client-admin, only from the facts given, no other numbers.
  `readOffer` also reads the body type (`Optional<String> bodyType`, through `enumOf`).
- `infrastructure/board/SampleBoard.java`: 4 offers per search, the third without a price. A load search with a destination gives loads to it. Price of a load:
  km x (1.05 to 1.55) x `TruckShare.of(weight)`; of a truck: km x the same range; km from `Distances`, 800 if unknown; rounded to 10. Body type: mostly TILT, some
  REFRIGERATED or null. Same search, same offers, as now.

### Package D: pages (after A)

- `web/SpeditorController.java`: `search()` calls only `scout.start()`, notice "Searching the boards and judging new offers. Reload in a minute.";
  `saveOffer` also calls `scout.start()`; the notice for an offer that fits nothing becomes "Saved, but it does not fit any free truck or open load."; both models of `offer_form` get `bodyTypes`.
- `web/DealController.java`: model attribute `advice` = `prices.forDeal(deal).orElse(null)`; constructor gets `PriceAgent prices`.
- `templates/speditor.html`: per offer, from `match.finds.get(offer.id)`: tag "Good offer" and the reason, or the reason in muted text if not interesting; the body type
  if known. The muted sentence about samples stays.
- `templates/deal.html`: inside the target price form for `clientAdmin`: "Suggested: 1480 EUR (1350 to 1600), from 6 similar offers." and the note; the input
  is filled with the suggestion when there is no target yet. Without a suggestion: "No suggestion: too few similar offers with a price, or an unknown town." Body type in the offer card.
- `templates/offer_form.html`: select "Body type", with an empty first option "Not known".

### Package E: tests and demo (after A, at the same time as B, C and D)

- Adapt to the new constructors and rules: `domain/DealTest.java`, `service/MatchServiceTest.java`, `infrastructure/board/SampleBoardTest.java`,
  `web/SpeditorFlowTest.java` (with `@MockitoBean OfferScout`), `demo/DemoAnalyzer.java` (judges offers with a price of 1.2 EUR/km or more as good),
  `demo/DemoConfiguration.java` (`scout.run()` instead of `matches.refresh()`), `infrastructure/ai/ClaudeAnalyzerTest.java`.
- New: `domain/DistancesTest.java`, `domain/TruckShareTest.java`, `service/PriceAdvisorTest.java` (median, part load, fallback to countries, too few, other
  body type, itself left out), `service/PriceAgentTest.java`, `service/OfferScoutTest.java` (judged once, again after a price change, budget used up, AI failure
  keeps the run going), `service/AiBudgetTest.java`; one test in `repository/RepositoryTest.java` for the finds queries: save, flush, clear,
  load by offer and truck, `isCurrent()`, then `judge()` without a lazy loading error (detach first).
- `SpeditorFlowTest`: a client-admin sees the suggestion on the deal page and an employee does not.

The lead updates `docs/`, builds, runs all tests, tries the real AI and checks the pages.
