# Contributing to SeatSync

SeatSync is a portfolio project. These rules keep the history easy to read for the author and for anyone reviewing the repository later, including in an interview.

## Branches

Create a branch from `main` for every change. Use a short name that says what the branch is for:

| Kind of change | Pattern | Example |
| --- | --- | --- |
| New behavior | `feature/...` | `feature/user-signup` |
| A bug fix | `fix/...` | `fix/seat-hold-expiry` |
| Documentation only | `docs/...` | `docs/booking-flow` |

Use lowercase words separated by hyphens. One branch, one purpose.

## Commits

Use [Conventional Commits](https://www.conventionalcommits.org/). The subject line starts with a type, then a colon, then a short description in the present tense:

```text
<type>: <short description>
```

Types we use:

| Type | When to use it | Example |
| --- | --- | --- |
| `feat` | New behavior a user or caller can see | `feat: add login and return a JWT` |
| `fix` | Correct broken behavior | `fix: release the seat hold when payment fails` |
| `docs` | Documentation only | `docs: describe the 10 minute seat hold` |
| `chore` | Setup, tooling, or maintenance with no product change | `chore: ignore local env files` |
| `test` | Add or update tests | `test: reject a second booking for a held seat` |
| `refactor` | Restructure code without changing behavior | `refactor: move hold expiry into one place` |

Keep the subject under about 72 characters. Put extra detail in the body when the "why" is not obvious.

The first commit in this repository is `chore: initial project structure and documentation`.

## Every working day

Every working day ends with two things:

1. A commit of the day's work on a branch (or on `main` when the change is the day's complete slice).
2. A daily-log entry at `docs/daily-log/YYYY-MM-DD.md`.

The log records what was done, what was learned, decisions, problems, and the next step. If a day produces a decision that later readers must understand, also add or update an ADR in `docs/adr/`.

## Pull requests

Use the pull request template. Fill in the summary, the list of changes, how to test, and the checklist. Docs-only changes still say how a reviewer can check them (which files to read).

Do not commit secrets. Copy `.env.example` to `.env` locally and keep the real values only on your machine.
