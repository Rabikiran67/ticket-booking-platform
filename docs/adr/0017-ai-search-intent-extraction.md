# ADR 0017: AI search extracts filters, then the catalog search runs

## Status

Accepted

## Context

A person types "comedy shows in Bengaluru this weekend under 500" and expects real events. A model that answers in prose can invent a show that is not in the database. The catalog already has a tested search: city, category, language, a price ceiling, and a date range.

The model has to run somewhere. A laptop can run a small local model through Ollama. A hosted model is optional and costs money per call. Either way the sentence can contain personal detail, and a hosted model means that sentence leaves our network.

## Decision

The model only turns the sentence into a `SearchIntent`: city, categories, date range, max price, language, leftover words, and a confidence from 0 to 1. `SearchIntentValidator` drops anything that is not a real city, a real category, a date from today through the next 60 days, or a price from 1 to 100000. The existing event search then runs those filters. The model never reads or writes the database.

`POST /api/v1/search/ai` is public. If the model times out (default 5 seconds), errors, or returns confidence below 0.4, the same endpoint runs a normal title search with the raw sentence and returns `source: FALLBACK`. The page still shows results.

Parsed intents are cached in Redis for 10 minutes. The key is a hash of the lower-cased trimmed sentence plus today's date in Asia/Kolkata, so "this weekend" does not reuse yesterday's dates. Each IP, and each logged-in user id, gets 10 AI searches per minute. The limit is a fixed window: `INCR` plus `EXPIRE`. Over the limit the response is 429 with `Retry-After`.

Local runs use the `ai-ollama` profile (`OLLAMA_BASE_URL`, `AI_MODEL`, default `llama3.2:3b`). `ai-anthropic` is optional and reads `ANTHROPIC_API_KEY` from the environment. The key is never committed.

## Consequences

- A wrong or malicious sentence cannot invent events or reach admin data. The worst case is a bad filter, which the validator narrows, or a keyword search.
- The page works when Ollama or the hosted model is down.
- A hosted call sends the sentence, the system prompt (today's date, the city list, the category names), and nothing else. Titles, emails, and booking rows stay in our database.
- A local `llama3.2:3b` call costs no money and needs about 4 to 6 GB of RAM. A small hosted model is a few fractions of a cent per call. The cache and the rate limit exist so a loop cannot multiply that.
- We measure the model with a golden set of 25 sentences, not only with unit tests, because a mocked model never shows whether "kal raat" became tomorrow.

## Alternatives

Let the model write the SQL or the JSON list of events. That is shorter to build and can name shows that do not exist. We rejected it.

Skip the validator and trust the JSON. A model can still return a city we do not have, a date in 1990, or a price of zero. The search would then hide every event or match the wrong ones.
