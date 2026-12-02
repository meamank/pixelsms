# Finance extraction assessment

Reviewed 7 November 2026. Source workspace: `/Users/aman/Developer/reverse-sms-app`. This document records the feasibility review before implementation. The subsequent independent implementation is described in [finance-tracking.md](finance-tracking.md); no recovered native binary or model assets were added to PixelSMS.

## Conclusion

The recovered data is a substantial reference for broad Indian bank coverage. It does not establish coverage of every bank, message template, language or edge case. Use a pluggable finance extraction layer with explicit validation and measured coverage. Evaluate the original runtime separately before considering it as an engine dependency; do not equate faithful model decoding with correct financial extraction.

## Findings verified locally

- Fifteen en-IN models; transaction has 2,581 detectors, balance 1,886, bill 2,797. Shared language/sender definitions contribute to these totals, so detector counts are not counts of supported banks/templates.
- `bank-sender-rules.json` contains 514 sender detectors mapping to 383 distinct output labels. Labels include banks, wallet-related institutions, aliases and spelling variants such as `Federal Bank` and `FederalBank`; 383 is not a verified institution coverage count.
- The 166 financial/OTP/classifier regex candidates are components selected heuristically. Full detector predicates, presence/absence constraints, dependencies, scoring and output mapping matter.
- Transaction output includes amount/currency, direction, success, account identity/type/institution, reference, counterparty, time, balance, credit limits and outstanding. Account-type mappings include bank account, debit card, credit card and wallet.
- Balance output has account, snapshot date, amount/unit and category. Bill output includes due date, total/minimum due, paid amount, status, account and provider. Investment output includes type, buy/sell, quantity and monetary amount.
- Three relationship decoder/round-trip tests and ten existing input-preparation checks passed when rerun. All fifteen packaged model hashes match the APK manifest, and the AAR matches its recorded hash. These are structural/preprocessing checks.
- The native smoke routine checks non-null outputs and lifecycle, not expected financial fields or accuracy. No Android execution or original-app behavioral parity result is supplied. I did not execute the extracted native engine in this review.

## Integration limitations

1. The AAR contains the original SMS Organizer `libsmstee.so`, not an independent source implementation. The new JNI wrapper calls inferred, version-specific C++ interfaces. Linking without undefined symbols does not demonstrate execution or semantic parity.
2. The AAR declares minimum API 26; PixelSMS supports API 24. Native artifacts cover ARM64 and ARMv7, not x86/x86_64. Any native route needs an explicit compatibility/fallback plan.
3. I inspected ELF program headers in the AAR: the original libraries have 4,096-byte LOAD alignment on both ABIs; the new wrappers have 16,384-byte alignment. Updating only the wrapper does not establish 16 KB compatibility of the dependency.
4. `SmsInput.normalizeBody` deletes all characters above ASCII 127 after NFD normalization. This removes the rupee symbol and Indian-language text. The sender formatter also has fixed-length prefix assumptions and default-locale case conversion. Preserve these only in a fidelity adapter; do not make them our general normalizer.
5. Transaction output templates default currency to INR, direction to debit, success to true and conflatable to true. Bill currency is fixed to INR in its template. Treat outputs as candidates and distinguish explicit evidence from defaults. Engine scores are not demonstrated to be calibrated probabilities.
6. Application-level category overrides/routing/validation are not integrated in the bridge. Unknown numeric flags remain preserved, with runtime semantics not independently implemented.
7. No license/notice granting redistribution was found in the provided workspace. The recorded provenance is a packaged third-party APK. Permission to ship its original binaries/models is not established by these artifacts.

Official Android native compatibility guidance: https://developer.android.com/guide/practices/page-sizes

## PixelSMS design

Existing `data/messages/MessageRepository.kt` supplies stable transport/message IDs, SMS body, timestamp, address and subscription metadata. Keep those IDs as provenance. `ui/messages/MessageClassifier.kt` is a latest-preview keyword display hint; do not use it to choose the complete finance corpus or decide that money moved.

The original proposed files below are relative to `app/src/main/java/com/example/pixelsms/`. The implemented layout differs; see the implementation document:

| File | Responsibility |
| --- | --- |
| `data/finance/FinanceSmsSource.kt` | Guarded, cancellable, paged incoming SMS scan plus incremental updates; independent of inbox UI pages/categories. |
| `domain/finance/FinanceEvent.kt` | Typed transactions, balance snapshots, card activity, bill obligations/payment updates and source provenance. |
| `domain/finance/Money.kt` | Decimal-safe amount/currency handling; unknown currency remains unknown. |
| `data/finance/parser/SmsNormalizer.kt` | Preserve Unicode, normalize currency/whitespace and sender aliases without losing originals. |
| `data/finance/parser/FinanceExtractionEngine.kt` | Pluggable extraction boundary returning candidates with rule/parser versions and evidence. |
| `data/finance/parser/FinanceValidator.kt` | Reject OTP-only, promotional, failed, pending, negated and future-action text as completed money movement. |
| `data/finance/parser/BankRuleRegistry.kt` | Canonical institutions, sender aliases, versioned institution-specific rules and generic fallbacks. |
| `data/finance/FinanceReconciler.kt` | Account association, duplicate notifications, reversals, bill updates and transfer/card-payment double-count prevention. |

A native adapter should first live in a separate research/test harness. Run it on synthetic/anonymized messages, check exact expected outputs, ABI/page-size behavior, time/memory costs and stability. A production Kotlin engine is a separate implementation task: reading decoded JSON does not reproduce unimplemented native scheduling/scoring/flag semantics.

Store raw SMS only in Android's provider, as already agreed. A finance persistence layer, if adopted, stores derived events, snapshots, user corrections, source references and parser versions rather than another SMS inbox. Deletion/reparse and role-loss policies need to be explicit. An initial parser can be exercised without deciding the persistence schema yet.

## Required correctness cases

- Completed debit/credit versus OTP authorizations, payment requests, failed/pending actions, negations and future auto-debits.
- Refunds/reversals linked to original events where evidence permits; never silently delete transaction history.
- Card purchases, card repayments, wallet top-ups and own-account transfers classified by financial meaning, not merely the word credited/debited.
- Bank debit plus card credit plus bill-paid notices representing one repayment, not multiple expenses.
- Transaction amount versus available/ledger balance, outstanding balance, total credit limit, available limit and minimum bill due.
- Multiple amounts/accounts/events in one message and one event announced in multiple messages.
- Account masks/last-four collisions, ambiguous institutions, bank aliases/rebrands and legitimate repeated same-amount payments. Do not merge accounts or events based only on amount/date/last four.
- INR separators/decimals, rupee symbols, foreign currencies, Unicode spaces and Indian-language text. Use decimal-safe arithmetic.
- Explicit transaction dates versus SMS receipt time; date-only/ambiguous dates and historical relative dates. Bill reminders must use their actual due date.
- SMS edits/deletions, partial history and out-of-order messages. Balance snapshots remain 'last reported as of' observations, not guaranteed live bank balances.

## Next concrete step

Create a labeled fixture corpus and a bank/template coverage matrix before wiring Finance UI. Include positive and negative examples per template and assert every expected field, status and account association. Keep holdout examples separate from rule development. Track precision/recall and field correctness per bank/template, unknown/ambiguous rates and processing performance. Never label raw engine output itself as ground truth.

Then implement typed events, normalization and validation, followed by high-priority bank templates and generic fallbacks. Expand coverage through failing fixtures, retaining unknown/ambiguous candidates for review instead of inventing confident transactions.
