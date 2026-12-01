# Subscriptions and payments — €2.99 a month billed yearly, or €3.99 a month

> **Payments are paused.** `app.billing.enabled` is hardcoded to `false` in
> `application.yml` until launch, so the `BILLING_ENABLED` variable is ignored.
> Every account gets the full Supporter plan with no trial. The code below stays
> in place; to bring billing back, restore `${BILLING_ENABLED:false}`.

Extrablatt now has a **free week** of the full plan, then a paid **Supporter**
plan: €2.99 a month billed yearly (€35.88 paid once for 12 months), or €3.99 a
month. Reading in the browser stays free after the week; sending to Kindle does
not. This note records why those numbers, what a Swiss company changes about
charging European consumers, how the code implements it, and what still has to
be filled in by hand before anyone is charged.

The short version of the money: yearly is still the plan to steer people to
(one processor fee instead of twelve), and €2.99 / €3.99 is high enough that fees
and VAT do not eat the margin. The short version of the law is unchanged: the
order button and the public `/cancel` page are required.

## Current offer

| | Free week | Supporter yearly | Supporter monthly |
|---|---|---|---|
| Price | €0 for 7 days, no card | €35.88 paid once for 12 months (€2.99/month) incl. VAT | €3.99 / month incl. VAT |
| Kindle sends | full paid allowances | no monthly limit, 50/day | same |
| After it ends | reading stays; sending needs a plan | renews until cancelled | renews until cancelled |

Accounts that existed when charging began stay **grandfathered**. There is no
ongoing free send ration.

## Why €2.99 a month billed yearly and €3.99 a month

A payment processor's fixed per-transaction fee does not shrink with the price, so
at these amounts it still matters, but much less than at €2:

| Price | Stripe EEA card | Paddle (merchant of record) |
|---|---|---|
| €1 / month | 27.7% | 51.0% |
| €2 / month | 15.2% | 28.0% |
| €2.50 / month | 12.7% | 23.4% |
| **€3.99 / month** | **~7.8%** | ~18% |
| €24 / year | 3.7% | 6.9% |
| **€35.88 / 12 months** | **~2.2%** | ~6% |

Twelve small charges cost twelve fixed fees; one larger charge costs one. Hence
the shape of the offer: **the yearly plan is the one to steer people to**, at
€35.88 paid once for all 12 months — advertised as €2.99 a month — and
the monthly plan exists for people who will not prepay a year. The annual
discount against 12 × €3.99 is about 25%, which is large enough to reward the
commitment without making monthly billing look punitive.

Earlier drafts used €24 / €2.50. Those amounts left too little after VAT and the
€0.25 card fee, and sat well below what comparable readers charge.

Running costs are almost entirely fixed, plus roughly €0.05 a month per active
reader, because the only cost with a real unit price is e-mail: one article sent is
one e-mail. The full model, with the fee and cost figures it is built from, is in the
appendix at the end.

### Hosting on Railway

Railway meters per second — $10 per GB of RAM per month, $20 per vCPU, $0.15 per GB of
volume, $0.05 per GB of egress — and the plan fee is a **floor, not a cap**: Hobby is
$5 with $5 of usage credit, and anything above that is billed on top. For this app,
one always-on service plus Postgres:

| | Per month |
|---|---|
| Memory (0.6 GB app + 0.35 GB Postgres) | $9.50 |
| CPU (0.05 + 0.02 vCPU) | $1.40 |
| Volume (2 GB) | $0.30 |
| Egress | $0.20 |
| **Metered usage** | **$11.40** — so the Hobby bill is $11.40, not $5 |

Two things follow.

**Memory is 83% of the bill.** Everything else is noise. `Dockerfile` sets
`JAVA_OPTS=-XX:MaxRAMPercentage=75` with no absolute cap, which is right for a VPS
with a known RAM size and wrong for Railway, where the per-service ceiling on Hobby is
48 GB: the JVM sizes its heap against what it thinks it may use, and G1 will grow the
heap rather than collect harder when it believes memory is plentiful. Railway then
bills the result. The app measures around 300 MB at rest, so **set an explicit
`-Xmx` on Railway** — `JAVA_OPTS` is already an environment variable, so this is
configuration and not a code change. Measure before and after rather than trusting
the figure above.

**The fixed cost has a step in it, and the step is Resend.** Resend's free tier is
3,000 e-mails a month with a 100/day ceiling; Pro is $20 for 50,000. So:

| | Per month |
|---|---|
| Railway + domain, Resend Free | ≈ €12 |
| Railway + domain, Resend Pro | ≈ €30 |

The 100/day ceiling usually bites before the monthly one — roughly 50 paying readers
sending 60 articles each, or fewer if a few of them send in bursts. Budget for the
step rather than being surprised by it.

Because e-mail is the cost, **the gate sits on Kindle delivery and nothing else**.
A new account gets the full paid allowances for seven days. After that there is
no monthly ration unless an operator configures one:

| | Free week | After the week | Supporter |
|---|---|---|---|
| Send to Kindle | full paid allowances | none | no monthly limit, up to 50 a day |
| Feeds | 50 | existing stay; no new ones | 50 |
| Newsletter inbox | yes | — | yes |
| Reading, categories, paged reader | yes | yes | yes |

No newsletter inbox after the week means a sender the account has never
received from is dropped rather than given a feed. Senders that already have a
feed keep delivering; an inbox address already handed out keeps working.

The daily cap stays in force for everyone, subscribers included. It is an abuse
guardrail rather than a plan limit — the thing that stops one account emptying the
e-mail budget in an afternoon — which is why the paid plan has one at all.

Both caps are enforced by reserving the send before the mail goes out: the
account's row is locked, the sends are counted, and the send event is written in
one short transaction, so two sends started at the same moment cannot both take
the last place. A delivery that fails gives its reservation back.

Every account that existed before charging began is **grandfathered permanently**.
The marketing page promised "no ads, no subscriptions, nothing to sell"; that
promise was made to those people. `V12__subscriptions.sql` writes them all in as
`GRANDFATHERED` with no end date. They cannot place an order (`BillingController`
and `SubscriptionService.placeOrder` both refuse it with a note), because the
`PENDING` order row would otherwise replace `GRANDFATHERED` before anything was paid.

### How many subscribers cover hosting

Assuming a paying reader sends 60 articles a month, which is €0.05 of e-mail:

| Plan | Net per subscriber | On Resend Free (€12/mo) | On Resend Pro (€30/mo) |
|---|---|---|---|
| €18.00 / year | €1.39 / month | 8.6 | 21.9 |
| €24.00 / year | €1.88 / month | 6.4 | 16.2 |
| €2.50 / month | €2.13 / month | 5.6 | 14.2 |
| €3.00 / month | €2.62 / month | 4.6 | 11.6 |
| €4.00 / month | €3.59 / month | 3.3 | 8.5 |

Break-even is measured in dozens of people rather than thousands, which is the shape of
the whole thing: a small fixed cost, a near-zero marginal cost, and a price that only
has to clear a low bar. The upside is correspondingly modest — 100 subscribers on a €24
yearly plan is about €2,300 a year. Enough to stop the hosting bill hurting; not enough
to justify spending much on tax advice, which is why the processor choice below turns on
compliance effort rather than on the fee.

### On the annual discount

The gap between the two prices is a decision in its own right, and it is easy to set by
accident. A conventional annual discount is 15–25% — "two months free" — which steers
people to yearly without making the monthly plan look like a punishment:

| Yearly | Monthly | Monthly per year | Implied discount | |
|---|---|---|---|---|
| €18.00 | €2.50 | €30.00 | 40% | steep |
| **€24.00** | **€2.50** | €30.00 | **20%** | **conventional — chosen** |
| €24.00 | €3.00 | €36.00 | 33% | steep |
| €24.00 | €4.00 | €48.00 | 50% | steep |

A very steep discount is not economically wrong — someone who pays monthly is worth
more per year, and monthly billing genuinely costs more to process. But at 50% the
monthly plan reads as a penalty for indecision, which sits awkwardly on a product whose
pitch is no ads, no tracking and cancel-from-anywhere. Worth choosing deliberately
rather than arriving at.

## Do you need a company, and does the Swiss KlG work?

**No, a company is not strictly required — but you have one, and it is the better
answer.** Stripe's Swiss terms open the door to "businesses (including sole
proprietors) and non-profit organisations located in Switzerland", so an
Einzelfirma would be enough for Stripe alone. A merchant of record like Paddle
expects a registered business, and a Kollektivgesellschaft entered in the
cantonal Handelsregister is one.

The entity is registered as follows, from the Zürich commercial register entry for
CHE-349.063.262. These are the details now in `/imprint`:

| | |
|---|---|
| Registered name | Kubri by Philipp Kurrle und Ali Abriani KLG |
| Legal form | Kollektivgesellschaft |
| Seat and address | Wehntalerstrasse 17, 8057 Zürich |
| Register | Handelsregisteramt des Kantons Zürich |
| Registration number | CH-020.2.010.172-0 |
| UID | CHE-349.063.262 |
| Registered | 11 September 2025 |
| Partners | Dr. Ali Abriani (Zürich) and Philipp Kurrle (Stuttgart), each with sole signing authority |
| Registered purpose | Development and distribution of software solutions, in particular for dental and medical practices |

Three things about that entry are worth acting on rather than filing away.

**The registered purpose does not cover this.** It describes dental and medical
practice software; Extrablatt is a consumer reader. That does not limit the
partnership's capacity to enter contracts, but it is worth settling with the
accountant whether this revenue belongs in the KlG's books, and widening the
purpose if it does.

**Liability is unlimited and joint.** That is what a Kollektivgesellschaft is. For a
business collecting €24 at a time the exposure is small, but it is the reason to
keep the terms, the withdrawal policy and the refund practice tidy rather than
approximate.

**One partner is domiciled in Stuttgart**, which is inside the EU. That single fact
bears on both of the hard questions below — the VAT one and the EU representative
one — and it is why they should go to an advisor as one question rather than three.

### The Swiss part that changes everything

Two registration thresholds apply on the Swiss side. Commercial-register entry is
mandatory once annual revenue passes CHF 100,000, and Swiss VAT registration is
mandatory once **worldwide** taxable turnover passes CHF 100,000 — worldwide, not
Swiss. Below that, no Swiss VAT is charged.

For EU VAT, Switzerland is a third country, and this is the single most consequential
fact in this document:

> A business established outside the EU that sells digital services to EU
> consumers must charge EU VAT **from its first sale**. There is no €10,000
> threshold — that threshold exists only for businesses established inside the EU.

So the comfortable reading in the first draft of this note — stay under €10,000 of
cross-border sales and charge no VAT — is not available to a Swiss company. From
subscriber number one, VAT is due at each customer's local rate: 19% for a German
customer, 22% for an Italian one, and so on.

Handling that yourself means registering for the **Non-Union One Stop Shop** in one
EU member state of your choosing (Germany's BZSt runs one), charging destination
rates, filing quarterly and keeping the records to back it up. Registration takes
effect from the start of the quarter after you apply, so it has to be done before
you sell, not after.

One caveat, and it is the Stuttgart partner again: all of the above assumes the
partnership has no fixed establishment inside the EU. If the business is in fact
partly run from Germany, that assumption may not hold, and the VAT position changes
— potentially to German registration, or to the Union scheme with its €10,000
threshold. Which way it falls depends on facts an advisor has to establish, not on
anything in this repository. A merchant of record makes the question moot for VAT
purposes, which is one more reason to prefer one.

## Stripe or Paddle: the actual difference

Both take card payments and both fire signed webhooks. The difference is not the
fee, and it is not the API — it is **who the law considers the seller.**

| | Stripe | Paddle |
|---|---|---|
| What it is | A payment processor | A merchant of record — the legal reseller |
| Who sells to your customer | You do | Paddle does; you sell to Paddle |
| EU VAT registration | Yours (Non-Union OSS, from sale one) | Paddle's; you need none |
| Charging correct local VAT rates | Yours to get right (Stripe Tax, +0.5%) | Paddle's problem |
| Quarterly OSS filings | Yours | None |
| Invoices to consumers | Yours to issue | Paddle issues them |
| Chargebacks and fraud | Yours to absorb | Paddle absorbs them |
| Cost on €24/year | ~€0.90 (3.7%) | ~€1.66 (6.9%) |
| Cost on €2.50/month | ~€0.32 (12.7%) | ~€0.58 (23.4%) |
| Payout | Direct, rolling | Weekly or monthly, net of fees |

> **This recommendation is conditional, and the condition may not hold.** Everything
> below assumes the partnership has no fixed establishment inside the EU. A managing
> partner lives in Stuttgart and runs the service from there, which may well make it
> EU-established — in which case the Union OSS scheme and its €10,000 threshold apply,
> the "from sale one" argument disappears, and **Stripe becomes the better choice** on
> both fee and integration effort. `docs/going-live.md` sets out how to settle that
> before choosing.

**For a Swiss company with no EU establishment, Paddle is the recommendation.** The
reasoning is entirely about the row that says "from sale one":

- Paddle costs about €0.62 more per subscriber per year — €124 a year at 200
  subscribers. That is less than one afternoon of a tax advisor's time, and OSS
  filings are quarterly, forever.
- Because Paddle is the seller, there are no cross-border consumer sales in
  Extrablatt's own books at all. The Non-Union OSS registration, the destination
  rate table, the quarterly returns and the consumer invoices all stop being
  yours.
- It also covers Swiss VAT (Paddle is registered for it at 8.1%), so the same
  arrangement handles Swiss customers.

Choose Stripe instead if the establishment question comes back "EU-established", if
you would rather own the tax stack — the fee is roughly half — or if monthly billing
becomes the main plan, where a merchant of record's 23% is not payable.

Both signature schemes are implemented and tested, but the two are not equally
finished. Stripe works with no code change, because a payment link carries
`client_reference_id` in its URL and hands it back on the callback. Paddle passes
account references through Paddle.js `customData` rather than a URL parameter, so it
needs one addition before it can go live; `docs/going-live.md` spells out what.

## What the law requires, and what the code does about it

None of this is legal advice; a Swiss operator selling to German consumers should
have this reviewed. But the items below are specific, and three of them are
already in the code because they could not be left to the copy.

### 1. The cancellation button (§ 312k BGB) — done, and it is why `/cancel` exists

German law requires a permanently available, clearly labelled cancellation button
that leads straight to a confirmation page, and requires the declaration to be
confirmed in text form with the date and time it arrived.

Two findings made this an engineering problem:

- **It may not sit behind a login.** The OLG Köln held (10 January 2025,
  6 U 62/24) that the button must be immediately visible and the path must not
  require credentials. Every payment provider's customer portal is reached by
  signing in or via an e-mailed login link, so **no provider portal satisfies
  this.**
- **It applies to prepaid annual plans too.** The BGH extended § 312k to contracts
  paid once that end automatically (22 May 2025, I ZR 161/24), so "it is a yearly
  prepay, not a subscription" is not a way out.

Getting it wrong is not fined; under § 312k Abs. 6 it gives every affected
customer the right to cancel at any time without notice.

Implemented in `CancellationController`: `/cancel` is in `SecurityConfig`'s public
paths, presents exactly the fields the statute lists (no more — asking for more is
itself a defect, which is why there is no password box), confirms with a second
button that says it cancels now, records the declaration in
`cancellation_requests`, shows it back for printing and e-mails the same
confirmation. Linked from the footer of both editions and from the marketing page.
Declarations from anyone but the signed-in owner are confirmed by e-mailed link
before they take effect; see "Who can make a cancellation take effect" below.

### 2. The order button (§ 312j BGB) — done, and it is why the order page is ours

The button that concludes the contract must be labelled so that it says ordering
costs money, and the essential terms — service, total price, term, renewal,
cancellation — must be shown prominently immediately before it. § 312j Abs. 4 makes
the consequence blunt: without a compliant button, **the contract does not come
into existence at all.** The BGH restated this on 9 October 2025 (I ZR 159/24),
holding a "Senden" button insufficient and the contract void.

A provider's hosted checkout labelled "Subscribe" is not something to gamble a
contract on, so `BillingController` serves the order page itself — the boxed
summary, then a button reading "Order with obligation to pay" — and only then
redirects to the provider for card details.

### 3. Withdrawal (§ 356 Abs. 4 BGB) — done

Consumers get 14 days. For a digital service the right lapses only on full
performance, and only where the consumer both consented to an immediate start and
acknowledged losing the right. Two separate statements, neither pre-ticked. The
order page has exactly that, `subscriptions.withdrawal_consent_at` records when it
happened, and `/withdrawal` carries the instructions and the model form.

### 4. Imprint (§ 5 DDG) — page exists, content is yours to fill in

A third-country provider has no origin-country shield: the OLG Hamm held
(17 December 2013, 4 U 100/13) that German information duties reach a site aimed at
German consumers whatever country it is run from. `/imprint` exists with every
required line marked. It must name the company and legal form, a real postal
address, a telephone number or equivalent fast contact, **the Swiss Handelsregister
and CHE number** (the LG Frankfurt held on 28 March 2003, 3-12 O 151/02, that a
foreign register must be disclosed), the VAT numbers, and the EU representative
below.

### 5. EU representative (Art. 27 GDPR) — establish whether you need one at all

The usual advice is that a non-EU controller offering a service to people in the EU
must designate a representative in the Union in writing, and that the "occasional
processing" exemption never applies to a service people sign up to and use
continuously. Both halves of that are true. But there is a prior question that is
easy to skip, and skipping it here would probably get the wrong answer.

**Art. 27 only applies "where Article 3(2) applies"** — that is, where the GDPR
reaches you *because* you offer services into the Union from outside it. If the GDPR
reaches you through Art. 3(1) instead, because you have an establishment in the
Union and the processing is carried out in the context of its activities, then no
representative is required. The EDPB says so explicitly in Guidelines 3/2018: a
controller subject to the GDPR under Art. 3(1) does not have to appoint one.

That is a live question here, not a technicality. A partner with sole signing
authority is domiciled in Stuttgart. The EDPB notes that the threshold for a "stable
arrangement" is low where the centre of activities is an online service — a single
person acting with sufficient stability can amount to an establishment. The catch is
the second limb: mere residence is not enough, the processing must actually be
carried out in the context of that person's activities in the Union. So the answer
turns on how the work is really organised, which is a fact, not a reading.

Two outcomes, and the imprint has room for either:

- **Established in Germany (Art. 3(1)).** No Art. 27 representative. Instead you get
  a lead supervisory authority in Germany and the one-stop-shop mechanism, and the
  VAT question above reopens.
- **Not established in the EU (Art. 3(2)).** Appoint a representative. What that
  actually takes is below.

Worth knowing either way: appointing a representative does **not** create an
establishment, does not trigger the one-stop-shop, and under Art. 27(5) does not
shield the partnership from action. It is a point of contact, not a liability buffer.

#### What appointing one involves

Not much, and it is mostly a contract rather than a project:

- **A written mandate.** Art. 27(1) requires the designation to be in writing; an
  e-mail exchange is not really it. The mandate should name the representative
  unambiguously and set out the scope of processing covered, the authority to be
  addressed by supervisory authorities and data subjects, how requests get forwarded
  in both directions and how fast, the representative's access to your Art. 30
  record, termination, and indemnities.
- **Established in a member state where your data subjects are.** One is enough even
  when readers are spread across the EU; Germany or Ireland are the usual choices.
  It can be a person or a company, and it can serve several clients — but it must not
  also be your data protection officer.
- **An Art. 30 record of processing activities.** This is the part with real work in
  it. Art. 30(4) puts an independent obligation on the representative to hold the
  record and produce it to a supervisory authority on request, so you have to write
  one and keep it current: purposes, categories of data subjects and data,
  recipients, transfers, retention, security measures. For Extrablatt that is a short
  document — accounts, feeds and articles, Kindle addresses, subscription state, and
  the e-mail and payment providers as recipients.
- **Naming it publicly**, in the imprint and the privacy notice, so data subjects and
  authorities can find it. Both pages have the slot.
- **A yearly fee.** Commodity services run roughly €200–€1,500 a year for something
  this size; the €2,000–€10,000 figures quoted around the web are for larger
  operations with audit support attached.

Sequence matters slightly: settle the Art. 3(1) question first, because if you are
established in Germany you would be paying a yearly fee for something the law does
not ask of you.

### 6. Prices are gross — done

Consumer prices must be total prices. Everything the app quotes is gross and says
"incl. VAT", and prices live in `app.billing.*-price-cents` so no page can quote a
different number from the confirmation e-mail.

### Checklist before switching `BILLING_ENABLED` on

- [ ] **Settle one question with an advisor first:** does the partnership have a
      fixed establishment in Germany, given a partner in Stuttgart? The answer
      decides the VAT route, whether an Art. 27 representative is needed, and which
      supervisory authority leads.
- [ ] Decide Stripe or Paddle; open the account under the KlG.
- [ ] If Stripe: register for Non-Union OSS **before** the first sale, and enable
      Stripe Tax. If Paddle: nothing, which is the point.
- [ ] Check whether worldwide turnover will pass CHF 100,000 (Swiss VAT) and
      whether the KlG's Handelsregister entry is current.
- [ ] Appoint an EU representative under Art. 27 GDPR — **unless** the establishment
      question above says you are covered by Art. 3(1), in which case say so on the
      imprint instead.
- [ ] Finish `/imprint`: a monitored contact mailbox, optionally a telephone number,
      the VAT position and the representative line. The registered company details
      are already in.
- [ ] Consider widening the KlG's registered purpose, which currently covers dental
      and medical practice software rather than a consumer reader.
- [ ] Have terms, withdrawal notice and privacy reviewed by a German lawyer. If the
      site is ever presented in German, the two statutory buttons must carry the
      literal wording "Verträge hier kündigen" and "jetzt kündigen"; the English
      equivalents in the code are written to be the "entsprechende eindeutige
      Formulierung" the statute allows for an English-language site, and that
      judgement is worth confirming.
- [ ] Set `BILLING_OPERATOR_EMAIL` — without it nobody is told to stop a payment
      when someone cancels.
- [ ] E-mail existing users first, telling them they are grandfathered.

## How it is built

Billing is **off unless `BILLING_ENABLED` is set**, following the pattern of
`app.newsletters.*`: unconfigured, there are no prices, no subscription menu, no
cancellation page, and every account keeps the full `app.limits.*` allowances. A
self-hosted copy is unaffected, because it is not the one collecting the money.

### Data

`V12__subscriptions.sql` adds three tables:

- `subscriptions` — one row per account: plan, status, interval, provider ids,
  `current_period_end`, `cancel_at_period_end`, `withdrawal_consent_at`. A missing
  row means the free plan. Existing accounts are inserted as `GRANDFATHERED`.
- `billing_events` — the provider's own event id as the primary key. Both providers
  retry and occasionally deliver twice; the insert is the lock, so a replay is a
  no-op instead of a second period. `V16` adds the retry bookkeeping described under
  "The payment path".
- `cancellation_requests` — the declaration itself, with the time it arrived,
  because § 312k Abs. 3 and 4 require it to be keepable and confirmable.
  `applied_at` says when it changed the subscription, if it did.
- `cancellation_tokens` (V17): SHA-256 hashes of the single-use links that let
  the account's owner confirm a declaration made without signing in. Deleted with
  the account; spent and expired ones are swept by the retention job.

### Entitlements

`EntitlementService` is the single answer to "what may this account do". Limits used
to be read from configuration at each call site; they now come from here, in this
order of precedence:

1. An administrator's custom daily limit (`user_send_limits`) — a decision about
   one account outranks the plan.
2. The plan: `app.limits.*` for Supporter, `app.billing.free-*` for free.
3. Billing disabled — everything is Supporter.

Administrative *blocking* deliberately stayed in `KindleMailService`: a block is not
an allowance, and an administrator pausing an account should outrank what that
account has paid for.

Access is not a simple status read. A cancelled subscription keeps its access to
the end of the period it paid for; a failed renewal keeps it for
`app.billing.grace-days` on top, which also covers the case where an active
subscription's renewal confirmation never arrived. That last one is the failure
mode of a lost webhook, and it is why the grace period exists at all.

### The payment path

```
Settings ▸ Subscription
        └─ /billing/order        our page: § 312j summary + consent + priced button
             └─ POST             records PENDING, stores consent, redirects out
                  └─ provider hosted checkout (card details never touch this app)
                       ├─ /billing/return   "being confirmed" — grants nothing
                       └─ POST /webhooks/billing   signed; the only thing that grants
```

Three rules hold this together:

- **The webhook is authoritative and the return page grants nothing.** A reader who
  closes the tab still ends up subscribed; someone who crafts a request to
  `/billing/return` does not.
- **The webhook authenticates itself.** It follows `NewsletterInboundController` —
  public, CSRF-exempt — but a shared secret in a URL is not good enough for money,
  so the caller is verified by HMAC-SHA256 over the raw body with a timestamp
  freshness check. The body is read as bytes: re-serializing parsed JSON would
  change them and break every signature.
- **Nothing is deleted on the way down.** Losing a subscription changes allowances.
  Feeds, articles and reading position stay. A reader who lapses and returns a year
  later finds things where they left them, which is the only thing that makes
  someone resubscribe.

An event that cannot be applied is retried rather than parked. The commonest cause
is ordering: Stripe can deliver `customer.subscription.created` before the
`checkout.session.completed` that ties the subscription to an account, and the
first one then finds no account. `V16__billing_event_retries.sql` adds what the
retry needs to `billing_events`: an attempt counter, when the current attempt was
claimed, when the next one is due, and the subscription id and provider timestamp
of the event.

- The webhook answers such an event with a 503, so the provider redelivers it. A
  redelivery of a failed event claims it again; one that is processed or in
  progress is still a no-op.
- `BillingWebhookService.retryFailedEvents` runs every minute and retries due events
  from their stored payload. The signature was checked when the event arrived and
  is not checked again. Waits start at `app.billing.webhook-retry-backoff` and
  double, capped at six hours.
- After `app.billing.webhook-max-attempts` attempts the event stays failed with its
  reason on the row, the webhook answers 200 so the provider stops, and the admin
  grant is the fix.
- Before applying, an event is checked against the newest applied event for the
  same subscription. Subscription events carry the whole state, so an older one
  applied late would roll the subscription back; it is marked processed and
  skipped instead. A checkout event carries no state and never supersedes anything.
- A claim older than ten minutes without a result (the process died mid-apply) is
  taken over by the next delivery or sweep.
- Payloads redacted by the retention sweep cannot be retried from, so those are
  left to the provider's own redelivery.

`SubscriptionService.expireLapsed` runs nightly and expires subscriptions whose paid
period passed and whose provider never said so. Without it a lost webhook fails
silently and permanently, in either direction.

### The two seams left open

1. **Cancelling at the provider.** The app holds no provider API key, so a
   cancellation is recorded, confirmed to the reader, and e-mailed to
   `BILLING_OPERATOR_EMAIL` so the money is stopped by hand. At 25–100 subscribers
   that is a few minutes a month and no untested payment code. Closing it means one
   API call per provider in a `BillingProvider` implementation.
2. **Manual activation.** Callbacks go missing. Settings ▸ Telemetry has a per-user
   "Grant Supporter" control so a reader who paid and was not credited can be fixed
   without a database client, and so a complimentary subscription can be given out.

### Who can make a cancellation take effect

The form is public and asks for no credential, as the statute and the OLG Köln
require. It used to apply an ordinary cancellation for whoever typed an address, and
to e-mail a confirmation containing their free text to that address. That let anyone
stop a stranger's renewal, and let anyone send a message of their choosing from this
server's domain to any address with an account.

Now:

- **Signed in as the owner of the address given:** applied at once, ordinary or
  immediate, with the full confirmation on screen and by e-mail. Unchanged.
- **Anyone else** (not signed in, or signed in as another account): the declaration
  is recorded with the time it arrived and the operator is told. If the address
  belongs to an account with something to cancel, a single-use link goes to that
  account's own address, at most three per account per day. The link is valid for
  24 hours; only its SHA-256 hash is stored. Opening it shows a "Cancel now" button
  and changes nothing, because mail scanners open links; pressing the button (a
  CSRF-protected POST) spends the token in one statement and applies the
  cancellation exactly as for the signed-in owner. The confirmation that follows
  goes to the account's address and does not repeat the name, reference or reason
  the requester typed.
- The page after submitting is the same whether or not an account was found: it
  shows the time the declaration arrived and its type, says a link was sent if the
  address has a subscription, and shows no end date. The form does not reveal who
  has an account.

The legal nuance, for review before charging anyone: § 312k Abs. 2 and Abs. 4 ask
for a confirmation page and an immediate confirmation of receipt, and the BGH and OLG
Köln decisions are about not putting the path behind a login. The receipt (time and
type) is given on screen at once, and the declaration is stored. What waits for the
owner is the effect on the contract. The argument is that a declaration only binds
when it comes from the contracting party, and a typed address does not show that,
while an e-mailed link to the address on the contract does without requiring a
credential. A court could still read the extra step as a hurdle. If a lawyer
disagrees, the narrower fallback is to apply ordinary cancellations at once again
(they only stop a renewal) and keep the link only for immediate ones, while keeping
the requester's free text out of the e-mail.

## Appendix: reproducing the numbers

Rates current in August 2026: Stripe Germany 1.5% + €0.25 for standard EEA cards and
3.25% + €0.25 for non-EEA, Stripe Billing 0.7%, Stripe Tax 0.5%, SEPA Direct Debit
0.8% + €0.30, Paddle 5% + $0.50, Resend Pro $20 for 50,000 e-mails with $0.90 per
1,000 over, Railway $10/GB RAM and $20/vCPU per month with the plan fee as a floor.
Check them before acting on any of it.

```python
USD = 0.92
# Railway: 0.95 GB RAM and 0.07 vCPU across app + Postgres, 2 GB volume, some egress.
RAILWAY = 0.95 * 10 + 0.07 * 20 + 2 * 0.15 + 0.20   # $11.40 — above the $5 Hobby credit
FIXED_FREE_TIER = RAILWAY * USD + 18 / 12           # EUR 11.99 / month, Resend Free
FIXED_RESEND_PRO = FIXED_FREE_TIER + 20 * USD       # EUR 30.39 / month
EMAIL = 0.90 * USD / 1000                           # per e-mail beyond 50,000

def stripe(gross, pct=0.015, fixed=0.25, tax=True):
    return gross * pct + fixed + gross * 0.007 + (gross * 0.005 if tax else 0)

def paddle(gross):
    return gross * 0.05 + 0.50 * USD

# The whole argument for billing yearly, in two lines:
#   stripe(4.00) * 12 = EUR 4.30/yr  ( 9.0%)
#   stripe(24.00)     = EUR 0.90/yr  ( 3.7%)
#
# And the whole argument for a merchant of record, given VAT from sale one:
#   paddle(24.00) - stripe(24.00) = EUR 0.76/subscriber/year
```
