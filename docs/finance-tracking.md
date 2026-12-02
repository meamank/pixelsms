# Finance tracking implementation

Implemented 7 November 2026. The Finances destination now uses incoming SMS rather than samples. This is an independent Kotlin implementation informed by the reference assessment; none of the recovered proprietary native libraries or model assets is included.

## Available features

- Activity: recorded debit/credit totals for this month or all time, grouped by currency, plus source-linked transactions. Refunds are credits; explicit own-account transfers and recognized card repayments are separate from those totals.
- Accounts: last reported account balance, available and total credit limits, outstanding amount and report date. These are SMS observations, not live bank balances.
- Bills: explicit total/minimum due and due date, manual paid/unpaid status, and optional payment reminders.
- Review: ambiguous, failed, pending, future and authorization messages are excluded from confirmed totals. A user can open the source SMS and confirm an amount, currency, institution, account and direction.
- Excluded: reversible exclusions retained across rescans. Confirmations and exclusions are invalidated if the source SMS changes.
- Source actions open the real conversation. Activity, Review and Excluded support loading further records.

## Extraction and coverage

`domain/finance/FinanceParser.kt` owns the versioned parser. `BankRuleRegistry.kt` has independently maintained aliases for 40 institutions and common Indian English transaction, account/card balance and bill wording. INR, USD, EUR, GBP, AED, SGD, CAD and AUD currency-before-amount forms are recognized. Money uses BigDecimal throughout, including display and aggregation.

Normalization preserves Unicode and normalizes rupee symbols, Rs., whitespace and Unicode digits. English/en-IN wording and day/month date order are the automatic-extraction focus. Known-bank amounts with unrecognized wording become Review candidates. Unknown alphanumeric financial senders also go to Review. Numeric personal senders, clear promotions and messages without financial evidence are omitted.

Multiple movement amounts, conflicting directions and multiple account identifiers require review. Transaction amounts are separated from balances, credit limits, outstanding and minimum due. Explicit date, yearless date and relative bill dates are anchored to SMS receipt in the device time zone. Full due-date years are never truncated.

This does not establish all-bank, all-language or all-template coverage. Sender aliases identify a candidate institution, not verified bank authenticity. Multi-event SMS are reviewed rather than split automatically. Investment extraction, budgets and account linking are not included. Masked account identifiers can collide; account summaries should be checked against their source messages. Additional bank templates should be introduced with anonymized positive and negative fixtures, rather than added on the strength of a sender alias alone.

## Persistence and background work

`data/finance/FinanceSync.kt` scans incoming SMS in batches of 200 independently of inbox UI pages. WorkManager handles backfill; provider changes while Finances is open, newly received SMS and app startup schedule refreshes. Recent results can appear before the entire scan finishes. Stable date/ID pagination handles equal timestamps, scans are cancellable and serialized, and source fingerprints avoid reparsing unchanged messages.

`FinanceStore.kt` stores derived fields, source IDs/hashes, parser versions, user corrections, exclusions and bill status in a private no-backup SQLite database. Raw SMS bodies and sender addresses remain in Android's provider. Metadata fingerprints are also retained for nonfinancial incoming messages to avoid repeatedly parsing them. Processing stays on device.

A complete scan removes records whose source SMS was deleted. Interrupted or access-denied scans never prune existing records. Changes made while access is unavailable are reconciled on the next authorized full scan. Role loss preserves derived finance records while provider scanning and finance edits are disabled by the app's read-only mode.

Reference-based duplicate suppression requires account, institution, instrument, kind, reference, currency and amount. Same-amount messages without a reference are retained. This is conservative matching, not universal transaction identity resolution.

## Bill reminders

Reminders are off until enabled in Bills. The app requests notification permission when needed. Daily background checks and post-index checks notify for bills due today or tomorrow; WorkManager timing is approximate. The lock-screen public notification hides bank and amount details.

Only a payment with matching account, due date and currency, observed after the bill and covering its full amount, automatically marks that bill paid. Partial or ambiguous payments leave payment status unconfirmed. A user can explicitly mark paid or unpaid. Reminders ask the user to check whether the bill was already paid; SMS cannot independently verify settlement.

## Validation

- 49 JVM tests passed, including 15 finance parser tests.
- Full emulator suite: 118 passed, three expected assumption skips, zero failures. The skips cover opt-in live SMS/OTP probes and a denied-notification-permission condition that was not active.
- Finance device tests exercise 405-row equal-timestamp pagination, incoming-only scans, exact multicurrency totals, reference duplicates, source deletion/editing, stale corrections, interrupted scans, review pagination, bill matching and screen actions.
- Debug build and Android lint passed. Synthetic Activity, Accounts, Bills and Review screenshots were captured and inspected.
- Installed the updated build on the connected Motorola phone, opened Finances and verified successful completion of the finance indexing worker. No SMS was sent or deleted for this validation.

These checks establish the implemented behavior on the fixture cases, not a measured accuracy or coverage rate over every bank's real templates.
