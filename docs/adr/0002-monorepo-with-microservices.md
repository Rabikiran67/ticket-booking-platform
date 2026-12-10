# ADR 0002: Monorepo for services and the frontend

## Status

Accepted

## Date

2026-12-10

## Context

SeatSync is a microservice design: an API gateway, five backend services, and a React frontend. The services are separate processes with separate data. That split is about runtime ownership. It does not, by itself, decide how many Git repositories we use.

Two layouts are common:

- A **monorepo**: one Git repository that contains every service, the frontend, infrastructure, and docs.
- A **polyrepo**: one Git repository per service, plus another for the frontend.

This project has one author, a public portfolio audience, and a ten-week plan. Cross-cutting work will be normal: a booking change often needs a doc update, and later a frontend change, in the same week.

## Decision

We will keep SeatSync in one GitHub repository. Services live under `services/`, the frontend under `frontend/`, infrastructure under `infra/`, and written decisions under `docs/`.

The services are still separate applications. Sharing a repository does not mean sharing a database or importing another service's code. Folder boundaries are ownership boundaries.

## Consequences

What we gain:

- One clone and one history. A reviewer can see the gateway, the services, and the frontend together.
- One pull request can update a service and the docs that describe it. The daily log and the ADRs sit next to the code they explain.
- Shared project files (`.gitignore`, `.editorconfig`, CI workflows, the contributing guide) have one home.
- The load test, Docker files, and Kubernetes manifests can sit beside the services they run.

What we accept:

- The repository will grow. That is fine at this size and will get heavier if every build always rebuilds every service.
- GitHub permissions apply to the whole repository. That matches a single owner. It is a poor fit for a company that must hide one service from another team.
- Discipline has to replace the wall that separate repositories would provide. `booking-service` must not reach into `catalog-service` source code to read a show. It will call an API or consume an event.
- Later CI has to build and test the pieces that changed. A workflow that always builds everything will become slow. That is a Week 10 problem, and we are choosing the layout with that cost in mind.

If a service later needs its own release cycle or its own access policy, we can split it into another repository. That move would be a new ADR. We are not pretending the monorepo is permanent for every future team.

## Alternatives considered

- **One repository per service (polyrepo).** Each service would have a small history and could be deployed on its own cadence. For this project the cost is higher than the benefit: seven repositories to create, branch, and keep in sync, and a booking-flow change that would land as several pull requests that can merge in the wrong order. A recruiter would also have to open many repositories to see one product.
- **Backend monorepo and a separate frontend repository.** The UI would version independently, which helps when frontend and backend teams release on different days. Here the same person builds both, and the seat map will depend on booking behavior. Two repositories would split that work without buying an independent team.

We are choosing a monorepo because one person is building the whole system and the value right now is a single, readable history. We are not choosing it because microservices "must" share a repository. They must stay independent at runtime either way.
