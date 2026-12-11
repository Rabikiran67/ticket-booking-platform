# Frontend

The browser app. Sign in, browse, pick seats, pay on the test gateway, and see the ticket.

## Run

The four API services must already be running. From this folder:

```text
npm install
npm run dev
```

Open `http://localhost:5173`. The Vite server proxies API calls, so the browser never talks to ports 8081–8084 directly.

| Script | What it does |
| --- | --- |
| `npm run dev` | Dev server with the proxy |
| `npm run gen:api` | Regenerate `src/api/generated` from each service's `/v3/api-docs` |
| `npm run typecheck` | `tsc -b` |
| `npm run lint` | ESLint |
| `npm test` | Vitest, Testing Library, and MSW |
| `npm run test:e2e` | Playwright against the running local stack. Not part of CI |
| `npm run build` | Typecheck and production build |

`gen:api` needs each service started with the `local` profile, because Swagger is public only then. If a service answers 401, the script uses the matching file in `openapi/` instead. Those files match the Java records. `openapi-typescript` 7.13 still declares a TypeScript 5 peer, and this app is on TypeScript 6, so `.npmrc` sets `legacy-peer-deps`.

Node 22.21.1 (Maintenance LTS) runs this app. Active LTS is 26.15.0, and 22.24.0 is the 9 December 2026 security update. Upgrade when you can. You do not need to upgrade before `npm run dev`.

## Folders

| Path | What lives there |
| --- | --- |
| `src/app` | Router, session, and the page shell's providers |
| `src/features/auth` | Login, register, profile, and the Zod schemas |
| `src/features/catalog` | Home, search, and the event page |
| `src/features/booking` | Seat map, checkout, test payment, bookings, ticket, check-in |
| `src/components/ui` | shadcn-style button, input, and label. This code is ours |
| `src/components/common` | Header, footer, event card, empty state, skeleton |
| `src/api` | `apiClient`, generated types, catalog and auth calls |
| `src/lib` | `cn`, dates in Asia/Kolkata, token storage, the STOMP client |
| `src/styles/theme.css` | Colour, type, and spacing tokens |

`@/` maps to `src/`.

## Design tokens

The theme is Hallmark's **Darkroom**, amber colourway, with the fibre-paper colourway as light mode. One accent (the safelight), square corners, no shadow, no gradient. Display type is Sofia Sans Extra Condensed. Body type is Barlow. The wordmark `House` is a placeholder until the product name is chosen.

Dark mode is the `dark` class on `<html>`. The header button stores the choice in `localStorage` under `tb.theme`. With no choice, the page follows `prefers-color-scheme`. `prefers-reduced-motion` cuts animation down to a single frame.

## Proxy

More specific paths are listed first. A key that starts with `^` is a regular expression.

| Prefix | Service |
| --- | --- |
| `/api/v1/shows/{id}/availability` and `/api/v1/shows/{id}/holds` | booking, 8083 |
| `/api/v1/holds`, `/api/v1/bookings`, `/api/v1/tickets` | booking, 8083 |
| `/ws` | booking, 8083, with WebSocket upgrade |
| `/mock-gateway` | payment, 8084 |
| `/api/v1/payments` | payment, 8084 |
| `/api/v1/auth`, `/api/v1/users`, `/api/v1/admin/users` | user, 8081 |
| `/api/v1/cities`, `/api/v1/events`, other `/api/v1/shows` | catalog, 8082 |

The browser only sees port 5173, so the services do not send CORS headers. An API gateway replaces this table in deployment.

## Realtime

`src/lib/realtime.ts` keeps one STOMP connection to `/ws`. It reconnects with a delay that doubles up to 15 seconds. `useSeatUpdates(showId)` subscribes to `/topic/shows/{showId}/seats` and writes the changes into the TanStack Query cache with `setQueryData`. There is no second copy in React state. On each reconnect the page refetches availability, because a message may have been missed. The seat map also refetches every 60 seconds while the tab is visible.

The QR ticket is not an `<img src="/ticket.png">`. That request cannot send `Authorization`. The page fetches the PNG with the bearer token and shows `URL.createObjectURL`, then revokes the URL when the page unmounts.

`npm run test:e2e` runs Playwright in `e2e/` against the services already running on this machine.

## Credits

- Hallmark (`npx skills add nutlope/hallmark -a cursor`) for the Darkroom theme and the floor against generic UI. Installed for Cursor into `.agents/skills/hallmark`, which is not part of the product.
- shadcn/ui for the button, input, and label pattern (`class-variance-authority`, `clsx`, `tailwind-merge`). The files in `src/components/ui` are copied into the repo and restyled.
- Hairline, MIT, for empty and error figures: [Loupe](https://hairline.lucasmarkes.com/figures) when a search matches nothing, [Sieve](https://hairline.lucasmarkes.com/figures) when a date has no shows, [Rail](https://hairline.lucasmarkes.com/figures) on the 404 page. Package `@lucasmarkes/hairline`.
- 21st.dev was not pasted in. Installing a component needs an `API_KEY_21ST`, and the closest public pieces (for example the [Day Strip](https://21st.dev/@joseestevez520/components/day-strip)) are a different interaction: a draggable time-of-day timeline, not seven show dates. The date strip, chips, cards, skeletons, and auth form in this app were written on the Darkroom tokens instead.
- Astryx is not used. See ADR 0015.

## Unslop pass

Checked against the usual "generated UI" tells:

| Before | After |
| --- | --- |
| Vite starter page: centred logo, gradient word, a counter button | Removed. The first screen is the week's shows in the chosen city |
| Purple-to-blue gradient, soft shadow cards, three marketing columns | Not added. One amber control, square rules, no shadow |
| "Hindi · 2 hr · UA" as one dotted line | Each fact is its own line |
| A button nested inside the login link | The login control is the link itself |
| Broken `example.com` posters painting a broken-image icon over the date strip | A failed poster falls back to a paper block with the category |
| A coloured seat grid with no text for held and booked | Held seats are striped and marked "–". Booked seats are crossed and marked "×". The accessible name includes the state |
| A countdown chip, a stepper, and a toast library | One line of remaining time, one sticky bar, one status sentence |
| A chat bubble, a sparkle icon, and a gradient "Ask AI" card | One ruled box, a small AI label, example sentences as buttons, and filter chips that match the rest of the page |
