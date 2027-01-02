# CLAUDE.md — City delivery TMS (ZAMMLER test assignment)

## What this is
A web service that runs a delivery order from the client's request to hand-over to the recipient,
in one city (Almaty). Roles: client, dispatcher, courier (mobile web), recipient (public tracking link,
no login), admin. It is a test assignment: the **base scenario must pass end to end** in the running
service, with no manual edits in the database.

**Source of truth: `docs/requirements.md`** (sections are referred to as §N). If code and spec disagree,
stop and ask. Never change behaviour described there silently; if you think the spec is wrong or
incomplete, say so and propose a change to `docs/requirements.md` in the same step.

UI language is **Russian**. Code, identifiers, commits and this file are in English.

## Stack (pin versions; don't upgrade a major version without asking)
- Backend: Java 21, Spring Boot 3.5.x, Spring Web, Spring Security, Spring Data JPA, Bean Validation,
  Flyway, PostgreSQL 16 driver, springdoc-openapi. Build: Maven with wrapper. Lombok: no.
- Tests: JUnit 5, AssertJ, Spring Boot Test, MockMvc, Testcontainers (PostgreSQL). Docker must be running.
- Frontend: Node 22 LTS, Vite, React 19, TypeScript (strict), React Router, Mantine (core, form,
  dates, notifications), TanStack Query, dayjs. No other UI kit, no CSS framework.
- Runtime: `docker compose` with three services: `db` (postgres:16), `backend`, `frontend` (nginx
  serving the built SPA and proxying `/api` to the backend). Same origin, so no CORS.
- Cloud (Render + Neon): one image from the root `Dockerfile`, Spring Boot serves the SPA from the jar
  (`SpaConfig`), profiles `cloud,demo`, database only from `SPRING_DATASOURCE_*`. See README.

## Repo layout
```
backend/            Spring Boot app (package kz.tms)
  src/main/java/kz/tms/
    config/         security, clock, openapi, web
    common/         error handling (ApiError, exceptions), phone normalizer, time utils
    auth/           login/logout/me/change-password
    order/          Order entity, OrderStatus, OrderService (all transitions), controllers, DTOs
    history/        OrderStatusHistory entity + repository
    user/, client/  users, clients, admin endpoints
    demo/           DemoDataSeeder (profile "demo")
  src/main/resources/db/migration/   Flyway: V1__schema.sql, V2__..., never edit an applied migration
  Dockerfile        multi-stage: maven:3.9-eclipse-temurin-21 -> eclipse-temurin:21-jre
frontend/           Vite React app
  src/api/          fetch client (credentials, CSRF header, ApiError), types, query hooks
  src/auth/         login page, current-user context, RequireRole route guard
  src/features/     client/, dispatcher/, courier/, track/, admin/
  src/shared/       status labels and colors (Russian), formatters (date/time/phone), layout
  Dockerfile, nginx.conf
docker-compose.yml  db, backend, frontend; app at http://localhost:8080
Dockerfile          cloud image only (SPA + API in one jar); docker compose does not use it
docs/               requirements.md, ai-notes.md, screenshots/
README.md           run instructions for a clean machine, test accounts
.gitattributes      LF for sources and mvnw, CRLF for *.cmd / *.ps1
```

## Commands
The user works in **PowerShell** on Windows; Claude Code's own shell there is Git Bash.
In README always give PowerShell commands. In your own shell use the bash form.

| What | PowerShell (user, README) | Git Bash (agent) |
| --- | --- | --- |
| Whole app | `docker compose up --build` | same |
| Reset data | `docker compose down -v` | same |
| DB only (dev) | `docker compose up -d db` | same |
| Backend tests | `cd backend; .\mvnw.cmd test` | `cd backend && ./mvnw test` |
| Backend run (dev) | `cd backend; .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev,demo"` | `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev,demo` |
| Frontend dev | `cd frontend; npm install; npm run dev` (http://localhost:5173, proxies /api to :8081) | same with `&&` |
| Frontend checks | `npm run lint; npm run typecheck; npm run build` | same with `&&` |

Ports: app (nginx) 8080; backend 8081 (not published by compose; in dev it runs on the host); db 5432 published
as 5433 for debugging. Swagger UI: http://localhost:8080/api/swagger-ui (springdoc paths moved under /api).
Do not use PowerShell 5.1-incompatible syntax (`&&`) in README.

## Domain rules (short form; full detail in §5, §8)
Statuses: CREATED (Новый), ASSIGNED (Назначен курьер), PICKED_UP (В пути), DELIVERED (Доставлен, final),
DELIVERY_FAILED (Не вручён), RETURNING (Возврат), RETURNED (Возвращён, final), CANCELLED (Отменён, final).

Allowed transitions (anything else -> 409 INVALID_TRANSITION):
| From | To | Who | Condition |
| --- | --- | --- | --- |
| — | CREATED | client, dispatcher | valid request |
| CREATED | ASSIGNED | dispatcher | active COURIER |
| ASSIGNED | ASSIGNED | dispatcher | reassign to another courier |
| ASSIGNED | CREATED | dispatcher | unassign |
| ASSIGNED | PICKED_UP | assigned courier | |
| PICKED_UP | DELIVERED | assigned courier | correct delivery code |
| PICKED_UP | DELIVERY_FAILED | assigned courier | reason required; attempt_count += 1 |
| DELIVERY_FAILED | ASSIGNED | dispatcher | retry: courier + new date; attempt_count < 3 |
| DELIVERY_FAILED | RETURNING | dispatcher | return (forced choice once attempt_count = 3) |
| RETURNING | RETURNED | assigned courier | |
| CREATED | CANCELLED | client (own company), dispatcher | reason required |
| ASSIGNED | CANCELLED | dispatcher | reason required |

- **All transitions live in `OrderService`**, one method per action, each checks role, ownership,
  current status and condition on the server. Hiding a button in the UI is not a check.
- Every transition (and creation) writes one row to `order_status_history` in the same transaction
  (from, to, changed_by, changed_at, reason, comment, courier_id at that moment).
- Delivery code: 4 random digits (`SecureRandom`), set on creation. Wrong code -> `code_attempts += 1`
  and the increment **must be committed** even though the request fails (don't throw inside a
  transaction that rolls it back). Response says how many attempts are left. At 5 wrong attempts
  delivery is blocked (409 CODE_LOCKED) until a dispatcher resets the counter.
- **The courier never receives `delivery_code`** in any response. The client card and the tracking page
  show it (tracking: only in CREATED, ASSIGNED, PICKED_UP, DELIVERY_FAILED).
- Optimistic locking: `orders.version` (`@Version`). Every action request body carries the `version`
  the user saw; mismatch -> 409 ORDER_CHANGED, message "Заказ изменился, обновите страницу".
- Visibility: client sees only orders of its `client_id`; courier only orders where `courier_id` = self;
  only an active user with role COURIER can be assigned. Return 404 (not 403) for someone else's order.
- Tracking: `GET /api/track/{token}` by random UUID, never by number. It never exposes sender phone,
  internal reasons or dispatcher comments.
- Order number `TMS-000123` from a DB sequence. Orders are never deleted.
- Validation (server is the authority; form shows the same errors): required fields per §8; phone
  `+7` + 10 digits, input like `8 777 123 45 67` normalised to `+77771234567`; delivery date >= today
  (Almaty); window start < end, >= 1 hour, inside 09:00–21:00.
- Time: store `timestamptz` in UTC; "today" and display use zone `Asia/Almaty`. Inject a `Clock` bean
  so tests can fix time. `delivery_date` is `date`, window is `time` (local).

## API conventions
- REST JSON under `/api/...`; endpoint list in §9 — use exactly those paths. One endpoint per action
  (`/assign`, `/pickup`, `/deliver`, ...), never a generic "set status".
- Error body everywhere (including 401/403/404 from Security):
  `{"code":"VALIDATION_ERROR","message":"Проверьте поля формы","fieldErrors":[{"field":"recipientPhone","message":"..."}]}`.
  Messages in Russian. Codes are stable UPPER_SNAKE strings the frontend may switch on.
- DTOs are records; never return entities. Separate DTOs per audience (client/dispatcher, courier, track).
- Auth: `POST /api/auth/login` (JSON email+password) creates an HTTP session (cookie `JSESSIONID`,
  HttpOnly, SameSite=Lax). CSRF stays **on**: `CookieCsrfTokenRepository` (cookie `XSRF-TOKEN`
  readable by JS), the frontend sends `X-XSRF-TOKEN` on every non-GET request. Passwords BCrypt.
  A blocked user (`active=false`) cannot log in.

## Frontend conventions
- One SPA. After login `GET /api/me`, redirect by role: CLIENT `/client/orders`, DISPATCHER
  `/dispatcher/board`, COURIER `/courier`, ADMIN `/admin/users`. `/track/:token` is public.
- All HTTP through `src/api/client.ts` (credentials: 'include', CSRF header, parses ApiError and shows
  `message` via Mantine notifications; field errors go to the form).
- Status labels and colors only from `src/shared/status.ts`. Dates shown as `DD.MM.YYYY`, times `HH:mm`.
- Courier screens and the tracking page are **mobile first, width 360 px**: big buttons, main action
  at the bottom, `tel:` link for phone, 2GIS link `https://2gis.kz/almaty/search/<encoded address>`.
  Dispatcher and client screens target desktop but must not break on a phone.
- Functional components, hooks, no global state library (TanStack Query + one auth context).

## Test data (profile `demo`, `DemoDataSeeder`, runs only if `users` is empty)
Password for all: `demo123`. admin@tms.local, dispatcher@tms.local, shop1@tms.local («Магазин Алма»),
shop2@tms.local («Цветы Медеу»), courier1@tms.local (Арман), courier2@tms.local (Дана),
courier3@tms.local (Ерлан, blocked). About 10 orders for today in Almaty: 3 CREATED, 2 ASSIGNED,
2 PICKED_UP, 1 DELIVERED, 1 DELIVERY_FAILED, 1 CANCELLED, real Almaty streets, phones +7700000000X.
Orders are created and moved **through `OrderService`**, so history and codes are real. Docker compose
runs the backend with profile `demo`.

## How to work in this repo (rules for the agent)
1. Work in small steps; one step = one reviewable change. Start by reading the relevant § of
   `docs/requirements.md`. Propose a plan first and wait for approval if the step is bigger than a
   couple of files.
2. After each change run the checks: backend `./mvnw test`; frontend `npm run lint`, `npm run typecheck`,
   `npm run build`. Don't say "done" with failing or skipped tests. Never disable, skip or delete a test
   to make it pass.
3. Business rules get tests: unit tests for every row of the transition table and every rule in §8
   (allowed and rejected), plus one end-to-end API test of the base scenario (§4 steps 1–8) and
   alternatives A, Б, В.
4. Don't add features, libraries or tables that the spec doesn't ask for. Out of scope (§12): SMS,
   auto-assignment, maps/geo, photos, payments, warehouse, self sign-up, offline. If something is
   missing to make a scenario work, ask.
5. Keep `README.md` and run instructions current in the same step that changes how to run things
   (ports, env vars, commands, accounts).
6. Never commit secrets beyond the demo defaults in `.env.example`; real `.env` is git-ignored.
7. Don't commit or push unless asked. When asked, use Conventional Commits (`feat:`, `fix:`, `test:`,
   `chore:`, `docs:`).
8. At the end of each step, give a short summary: what changed, how to check it by hand, anything
   you were unsure about or decided yourself.
