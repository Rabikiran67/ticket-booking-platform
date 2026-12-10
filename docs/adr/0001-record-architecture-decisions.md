# ADR 0001: Record architecture decisions

## Status

Accepted

## Date

2026-12-10

## Context

SeatSync will be built over many weeks: several services, a frontend, Redis holds, Kafka, and a deployment path. The interesting part of the project is why a design was chosen, not only the code that follows.

A README can describe the current shape. It is a poor place to keep every past choice, because it gets rewritten as the project moves. Chat notes and commit messages are easy to lose or too short to hold the trade-off.

We need a place inside the repository, next to the code, where an important decision stays readable after the code has moved on.

## Decision

We will record important architecture decisions as ADRs in `docs/adr/`.

Each ADR uses the structure in [0000-adr-template.md](0000-adr-template.md): Title, Status, Date, Context, Decision, Consequences, and Alternatives considered. Files are numbered. An accepted ADR is not rewritten to hide the original choice. A later change is a new ADR that supersedes the old one.

We will write an ADR for decisions that are expensive to reverse or that a reviewer would question. Examples: repository layout, how a seat hold works, how services communicate. We will skip ADRs for day-to-day coding details.

## Consequences

- The reason for a design stays in git, with a date, beside the code it affects.
- A new ADR is a small writing task before or when the decision is made. That is deliberate friction. It slows us down only for choices that deserve a written trade-off.
- The list in [docs/adr/README.md](README.md) is the index. A decision that is not on that list is not yet a project decision.
- Interviews and code reviews can point at a file instead of reconstructing the argument from memory.

## Alternatives considered

- **README only.** The overview would grow into a mix of current design and old reasons, and old reasons would be deleted during edits.
- **Notes outside the repository** (a personal wiki or chat). Those notes drift away from the commit that implemented the decision, and they are not what a reviewer of the public repo sees.
- **Commit messages only.** A good commit says what changed. It is usually too small to hold the alternatives and the costs.
