# ADR 0015: Frontend stack and design system

## Status

Accepted

## Context

The services are ready to browse: accounts, catalog, bookings, payments, and ticket email. The next surface is a browser app. It has to stay typed against the Java APIs, work on a laptop without an API gateway, and look like one product rather than a kit of unrelated widgets.

## Decision

The app lives in `frontend/` and is built with Vite, React, and TypeScript in `strict` mode.

- Tailwind CSS v4 supplies utility classes. shadcn/ui is the component base: the button, input, and label are source files in `src/components/ui`, owned by this repo, restyled with our tokens. They are not a versioned component library we import.
- Server data is loaded with TanStack Query. Forms use React Hook Form and Zod, with the same limits as the Java validation (email, password 8 to 72, full name 2 to 100).
- Routes use React Router's data router. `/me` is a protected route.
- `openapi-typescript` writes `src/api/generated/*.ts`. `npm run gen:api` reads each service's `/v3/api-docs` when that service is running with the `local` profile. If the live document is not public, the script falls back to the OpenAPI files in `frontend/openapi/`, which match the Java records.
- The Vite dev server proxies `/api` to the four service ports. The browser talks only to port 5173, so the services do not need CORS headers. In deployment, an API gateway or ingress is the single origin and replaces the proxy.
- The visual system is the Hallmark theme **Darkroom** (amber). Light mode uses that theme's fibre-paper colourway. Tokens live in `src/styles/theme.css`.
- Astryx is not used. It is its own design system on StyleX. Putting it next to Tailwind and shadcn would mean two styling engines and two sets of tokens.
- 21st.dev components are installed with an API key we do not have in this repo, so none of those packages were pasted in. The day strip, chips, cards, skeletons, and auth form were written here on the Darkroom tokens. Empty and error states use Hairline (`@lucasmarkes/hairline`, MIT).
- The access token is kept in memory and in `sessionStorage`. The UI reads only `exp` and `roles`. Refresh tokens in httpOnly cookies stay in the backlog.

## Consequences

- A field added on the server shows up in the TypeScript types the next time `npm run gen:api` runs, instead of being retyped by hand.
- The proxy is a development convenience. It is not a security boundary and it is not present in production.
- `sessionStorage` is readable by any script on the page. An XSS bug can steal the access token. The token is short-lived (15 minutes) and there is no refresh token yet. That trade-off is temporary.
- Darkroom forbids gradients, shadows, and a second accent. Later pages (the seat map) have to stay inside the same tokens.
