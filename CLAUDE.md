## Agent skills

### Issue tracker

Issues and specs live in GitHub Issues for `AlexandreXavier/hide-renascimento-android`. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default triage labels: `needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one root `GLOSSARY.md` + `docs/adr/`. See `docs/agents/domain.md`.

## Parity with HIDE para iPhone e iPad

This repo is HIDE para Android: native Kotlin and Jetpack Compose, the counterpart of HIDE para iPhone e iPad v1.0.1 (commit `9c5480f` of `AlexandreXavier/hide-renascimento-ios`).

- Before building or changing a screen or a behaviour, read its section in `docs/reference/ios-v1.0.1.md` and the matching iOS captures in `docs/reference/ios/`.
- Reproduce the behaviour iOS intends, with Material 3 components in its structure (ADR-0002). Record each deliberate difference in `docs/parity.md` in the same change, and add iOS defects you find to the list at its end.

## Engine and dependencies

- The engine is `hide-core` from `AlexandreXavier/hide-renascimento-desktop`, pinned to a commit and called through JNI (ADR-0001). Engine fixes land in that repo; here, only the pinned commit moves.
- The format contract is `docs/studio-format.md` in `AlexandreXavier/hide-renascimento-web`. That repo's JavaScript is AGPL: read the format document, write nothing from its code.
- Every dependency is open source under MIT, Apache, BSD or CC0 and works offline; the app declares no `INTERNET` permission (ADR-0006).

## Way of working

- One branch and one pull request per ticket, with CI green; the owner merges.
- Code and comments in English. Glossary, ADRs, specs, tickets and `docs/parity.md` in Portuguese (pt-PT), in the glossary's vocabulary.
