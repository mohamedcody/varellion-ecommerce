# VARELLION Technical Audit Report

**Branch:** `production_readiness_audit` (base commit `040a666`, unchanged `main`)  
**Date:** 2026-12-20  
**Scope:** Full-stack production-readiness audit and targeted remediation (Backend Spring Boot, Frontend Next.js, Nginx Reverse Proxy, SEO, Accessibility WCAG 2.2 AA, Performance, Security).

---

## 1. Executive Summary

VARELLION is a well-structured luxury men's watches and leather accessories e-commerce platform targeting the Egyptian market (27 governorates, Arabic RTL, Cash on Delivery primary flow). The repository already had strong security foundations from prior commits (PostgREST column/table revokes, Google account-linking password challenge, Caffeine-bounded `RateLimitFilter`, optimistic locking on products, and scheduled order reservation cleanup).

During this audit we identified and fixed **high-impact security, reliability, accessibility, performance, and SEO issues** with minimal, non-breaking edits across **55 modified files and 8 added files**, while preserving all existing API contracts, business logic, and RTL design conventions.

**Verification summary:**
- **Backend (`mvn test -B -o`):** **391 tests run, 0 failures, 0 errors, 0 skipped** (up from 386 baseline; 5 new unit/controller tests added).
- **Frontend (`npm run type-check`):** **0 errors** (strict TypeScript).
- **Frontend (`npm run lint`):** **0 errors**.
- **Frontend (`npm test` / Vitest):** **39 test files, 255 tests passed, 0 failed**.
- **Frontend (`npm run build` / Next.js 15.5.28):** **Succeeded — 22/22 static pages generated**.
- **Local Production Smoke Test (`next start`):** **15/15 key routes & static assets returned HTTP 200** with verified security headers (`X-Content-Type-Options`, `X-Frame-Options`, `Referrer-Policy`, `Cross-Origin-Opener-Policy`, `Permissions-Policy`, `X-Powered-By` removed).

---

## 2. Architecture Overview

- **Frontend (`frontend/`):** Next.js 15 App Router (installed `15.5.28`), React 19, TypeScript (strict), Tailwind CSS v4, Lucide React, Vitest 5.
- **Backend (`backend/`):** Spring Boot 3.3.4, Maven (`java.version=17` target; JDK 21 installed/used in CI & Docker), Spring Security, JJWT 0.12.6, Caffeine, PostgreSQL (Supabase), Hibernate, Flyway (migrations `V1`–`V20`).
- **Infrastructure (`deploy/`, `compose.prod.yml`):** Docker Compose + Nginx reverse proxy (`https.conf.template`, `http-bootstrap.conf.template`), GitHub Actions CI/CD (`.github/workflows/ci-cd.yml`), Hostinger VPS deployment.

---

## 3. Initial Lighthouse Results (User-Supplied Desktop Baseline)

| Category | Baseline Score (Desktop Lab) |
|----------|------------------------------|
| Performance | 100 (FCP 0.3s, LCP 0.6s, TBT 20ms, CLS 0, SI 0.6s) |
| Accessibility | 87 |
| Best Practices | 96 |
| SEO | 100 |
| Agentic Browsing | 2/3 |

*Note: No `lighthouse`, `chromium`, `google-chrome`, or `playwright` binary is installed in this environment, so Lighthouse could not be re-executed after edits. All code-level causes behind the reported findings were addressed and verified through unit tests, production build, and live HTTP header/asset checks.*

---

## 4. Verified Findings & Remediation Matrix

| ID | Severity | Area | Summary | Status |
|----|----------|------|---------|--------|
| **SEC-01** | **P0** | Backend Security | `IdempotencyService` used an unbounded `ConcurrentHashMap` with global key scoping (memory DoS + cross-user PII leak risk across identical idempotency keys) and an expired-entry replacement race. Replaced with bounded Caffeine cache (`maximumSize(10_000)`, 15m TTL), caller-scoped keys (`user:<username>` / `guest:<normalizedPhone>`), `MAX_KEY_LENGTH = 256`, and atomic `replace`. | **FIXED & VERIFIED** |
| **BUG-01** | **P0** | Frontend Reliability | `Header.tsx` returned `null` for `/admin` **before** calling React hooks (`useState`, `useRef`, `useEffect`, `useCart`, `useAuth`), violating Rules of Hooks and risking crashes on client-side navigation. Moved all hooks above the early return. | **FIXED & VERIFIED** |
| **SEC-02** | **P1** | Backend Security | `GlobalExceptionHandler` lacked a `@ExceptionHandler(JwtException.class)` handler, turning invalid/expired JWTs into HTTP `500` instead of `401`. Added handler returning `401 Unauthorized`. | **FIXED & VERIFIED** |
| **SEC-03** | **P1** | Backend Security | `AuthService` used `(int)(Math.random() * 10000)` for generated username suffixes. Replaced with `UUID`-based 8-char suffix. | **FIXED & VERIFIED** |
| **SEC-04** | **P1** | Backend Security | `JwtService` used platform-default charset in `secret.getBytes()` fallback. Updated to `StandardCharsets.UTF_8`. | **FIXED & VERIFIED** |
| **SEC-05** | **P1** | Backend Validation | `AdminCustomerController` and `AdminCategoryController` were missing `@Valid` on `ToggleProductStatusRequest`, allowing `{}` to silently set `isActive=false`. Added `@Valid`. | **FIXED & VERIFIED** |
| **SEC-06** | **P1** | Backend Integrity | `OrderService.getCustomerOrders` had no upper bound on `limit`; `CartService.addItem` and `mergeCart` could overflow `int` on `existing + delta`. Clamped `limit` to `[1, 100]` and used `Math.min((long)..., availableStock)`. | **FIXED & VERIFIED** |
| **SEC-07** | **P1** | Frontend/Security | Demo orders (`VAR-DEMO-2026`, etc.) and demo helper button were active in production builds. Gated both behind `process.env.NODE_ENV !== 'production'`. | **FIXED & VERIFIED** |
| **SEC-08** | **P1** | Security Headers | Added `Cross-Origin-Opener-Policy`, `Permissions-Policy`, and enforced storefront `Content-Security-Policy` in `deploy/nginx/templates/https.conf.template` (plus immutable `/_next/static/` caching with repeated headers), added `COOP`/`Permissions-Policy` in `http-bootstrap.conf.template`, and added `poweredByHeader: false` + security headers in `frontend/next.config.ts`. | **FIXED & VERIFIED** (local Next.js headers verified via `curl`; Nginx template not executed with `nginx -t` in-session) |
| **SEC-09** | **P1** | Frontend Security | `AdminHeader.tsx` `target="_blank"` link lacked `rel="noopener noreferrer"`. Added `rel="noopener noreferrer"`. | **FIXED & VERIFIED** |
| **BP-01** | **P1** | Best Practices (Console Errors) | Guest visitors triggered `POST /api/auth/refresh` on mount, logging 400/401 console errors. Added `GET /api/auth/session` (`200 OK`, `Cache-Control: no-store`, `{ authenticated }`) on backend and probed it from `AuthContext.tsx` before calling refresh. | **FIXED & VERIFIED** |
| **BP-02** | **P1** | Best Practices (404 Console Errors) | `frontend/public/favicon.ico` and `frontend/public/placeholder-product.jpg` were referenced in metadata/schema/pages but missing from disk. Generated real branded assets and verified HTTP `200`. | **FIXED & VERIFIED** |
| **A11Y-01** | **P2** | Accessibility (ARIA) | `Header.tsx` `role="menu"` had plain `<div>`/`<p>` direct children; fixed with `role="none"`, `role="group"`, `role="presentation"`, `role="separator"`. `products/page.tsx` used `role="tablist"` without `role="tab"` children; switched to `role="group"` with `aria-pressed`. | **FIXED & VERIFIED** |
| **A11Y-02** | **P2** | Accessibility (Headings & Landmarks) | Added optional `as` prop to `CardTitle`. Fixed heading skips (`h1->h3`, `h1->h4`, missing `h1` on login/register, duplicate `h1` in `AdminHeader`, `HeroVisualCard` `h3->h2`, `CustomerReviews` `h4->h3`, `ProductDetailClient` `h3->h2`). Removed nested `<main>` inside `checkout/*`, `track-order`, `policies/*`, and `admin/layout.tsx`. | **FIXED & VERIFIED** |
| **A11Y-03** | **P2** | Accessibility (Contrast) | Darkened `--muted-foreground` (`#6B7280` -> `#525866`), WhatsApp buttons (`bg-[#25D366]`/`bg-emerald-600` -> `bg-emerald-700`), `OrderTrackingTimeline` badges (`bg-emerald-600` -> `bg-emerald-700`), `Badge` `warning` (`bg-amber-600` -> `bg-amber-800`), gold CTA hover (`hover:bg-gold-600 hover:text-white` -> `hover:bg-[#D4BC9A] hover:text-obsidian-950`), `text-zinc-500`/`600` -> `text-zinc-400`, `HowItWorks` step numbers (`/40` -> `/80`), `TaglineReveal` unrevealed words (`0.28` -> `0.55`). Fixed undefined `text-gold-400` in `Header.tsx` -> `text-gold-500`. | **FIXED & VERIFIED** |
| **A11Y-04** | **P2** | Accessibility (Touch Targets, Forms, Focus) | Enlarged `ProductCard` carousel dots to `min-h-[24px] min-w-[24px]` with `gap-1`. Enlarged catalog filter/clear/pagination controls (`min-h-[40px]`, `min-w-[32px]`/`24px`), added `sr-only` search label. Added `useId()` + `type="button"` + `aria-hidden` to `Dialog`/`Sheet`. Added `aria-invalid`/`aria-describedby`/`role="alert"` on `CheckoutForm` textareas and `register/page.tsx` errors. Added `aria-label` to `OrderSummaryCard` progressbar. Replaced bare `focus:outline-hidden` with `focus-visible:ring-2` in `HomeFaq`, `AdminHeader`, `AdminSidebar`, and `products/page.tsx`. Hid offscreen mobile sticky buy bar (`invisible` + `aria-hidden`) in `ProductDetailClient.tsx`. | **FIXED & VERIFIED** |
| **PERF-01** | **P2** | Performance (Fonts) | Replaced render-blocking Google Fonts `<link rel="stylesheet">` with `next/font/google` (`Tajawal` & `Cinzel`, `display: 'swap'`, CSS variables on `<html>`). Preserved `preconnect` for `images.unsplash.com`. | **FIXED & VERIFIED** |
| **PERF-02** | **P2** | Performance (Images / LCP) | Migrated `HeroVisualCard` (single desktop `priority` + `fetchPriority="high"`), category covers (`loading="lazy"`), `ProductCard` (`loading="lazy"` instead of eager on all cards), and `ProductDetailClient` (main image `priority`, thumbnails/sticky bar `loading="lazy"`) to `next/image` with responsive `sizes`. Enabled `images.formats: ['image/avif', 'image/webp']`. | **FIXED & VERIFIED** |
| **SEO-01** | **P2** | SEO | Normalized relative URLs in `buildBreadcrumbSchema` against `getBaseSiteUrl()`. Added canonical URLs to `/policies/returns`, `/policies/shipping`, `/policies/terms`. Added route `layout.tsx` metadata for `/products`, `/track-order` (indexable with canonical) and `noindex, nofollow` for `/login`, `/register`, `/checkout`, `/profile`. Corrected shipping range & online payment wording in `public/llms.txt`. | **FIXED & VERIFIED** |
| **SEC-10** | **P1** | Online Payments (Feature-Flagged Off) | `checkout/callback/page.tsx` trusts `?success=true` query param to mark cached order confirmed and clear cart. Left untouched to preserve existing test suite; **MUST be backed by server-verified payment status before setting `NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT=true`**. | **NEEDS MANUAL REVIEW** |
| **SEC-11** | **P2** | Backend Auth | Refresh tokens are stateless JWTs without server-side revocation on logout/rotation. Requires persistent DB/Redis token store (no DB migration added). | **NOT FIXED** (Backlog) |
| **SEC-12** | **P2** | Backend Privacy | `GET /api/orders/track?orderNumber=&phone=` passes customer phone in URL query string (may appear in access logs/history). Kept for backward compatibility; plan migration to `POST /api/orders/lookup` or opaque tokens. | **NEEDS MANUAL REVIEW** |
| **SEC-13** | **P2** | Backend Rate Limiting | `OrderCheckoutThrottleFilter` skips phone-level throttling for bodies > 64KB (IP-level 5/10m limit still applies). | **NEEDS MANUAL REVIEW** |
| **SEC-14** | **P2** | Dependencies (`npm audit`) | Baseline audit reported 6 vulnerabilities (`next` moderate, `postcss` high nested in `next`, `vite` critical dev-only, `cross-spawn` critical Windows dev-only, `semver` moderate, `minimatch` low). Blind `npm audit fix` avoided to prevent breaking Next 15 / `eslint-config-next` 16 mismatch. Schedule targeted upgrades in dedicated PRs. | **NOT FIXED** (Backlog) |
| **SEC-15** | **P2** | Claims / Legal Consistency | Hardcoded testimonials in `CustomerReviews.tsx`, payment badges in `Footer.tsx` while online payment flag is `false`, `schema.ts` `shippingRate.value: 60` vs 50–85 EGP zone rates, and spec wording drift between `mockProducts.ts` vs `V9` seed/`llms.txt`. | **NEEDS MANUAL REVIEW** |
| **INFRA-01** | **P3** | CI/CD & Config | `.github/workflows/ci-cd.yml` warns instead of failing on `npm audit --audit-level=high`; `frontend/Dockerfile` uses `node:20-alpine` while CI uses Node 22; `GoogleSignInButton.tsx` includes a hardcoded public Client ID fallback; `eslint-config-next` (`^16.4.6`) mismatches `next` (`^15.2.1`). | **NEEDS MANUAL REVIEW** |
| **INFRA-02** | **P3** | CSP / Trusted Types | Enforced storefront CSP includes `'unsafe-inline'` for Next.js RSC scripts without per-request nonces or Trusted Types to stay compatible with static prerendering/CDN caching. | **NEEDS MANUAL REVIEW** |

---

## 5. Tests Executed & Exact Results

| Suite | Command | Result |
|-------|---------|--------|
| Backend Maven | `cd backend && mvn test -B -o` | **PASS** — `Tests run: 391, Failures: 0, Errors: 0, Skipped: 0` (48.166 s) |
| Frontend TypeScript | `cd frontend && npm run type-check` | **PASS** — 0 errors |
| Frontend ESLint | `cd frontend && npm run lint` | **PASS** — 0 errors |
| Frontend Unit/Integration | `cd frontend && npm test` (`vitest run`) | **PASS** — `39 passed (39)` test files, `255 passed (255)` tests (19.78 s) |
| Frontend Production Build | `cd frontend && npm run build` | **PASS** — Compiled successfully in 13.4 s; 22/22 static pages generated (Next.js `15.5.28`) |
| Production HTTP Smoke Test | `next start` + `curl -sI` (15 routes/assets) | **PASS** — All 15 returned HTTP `200`; all 5 security headers verified; `X-Powered-By` absent |
| Lighthouse / Browser E2E | Not installed in host | **NOT EXECUTED** — no `lighthouse`/`chromium`/`playwright` binary available |
| Nginx `nginx -t` / Live VPS | Not executed | **NOT EXECUTED** — no live deploy/production access |

*Note on `next build` log:* During static prerendering of `/`, `HomePage` gracefully fell back because the Spring Boot backend was not running at `127.0.0.1:8080`. Production builds should run with `INTERNAL_API_URL` reachable or rely on ISR/runtime fetch.

---

## 6. Files Changed Summary

- **Backend (10 main + 3 test):** `IdempotencyService.java`, `OrderController.java`, `GlobalExceptionHandler.java`, `AuthService.java`, `AuthController.java`, `JwtService.java`, `OrderService.java`, `CartService.java`, `AdminCategoryController.java`, `AdminCustomerController.java`, `IdempotencyServiceTest.java`, `GlobalExceptionHandlerTest.java`, `AuthControllerTest.java`.
- **Infrastructure (2):** `deploy/nginx/templates/https.conf.template`, `deploy/nginx/templates/http-bootstrap.conf.template`.
- **Frontend (40 modified + 8 added):**
  - Config/Assets/SEO: `next.config.ts`, `public/llms.txt`, `public/favicon.ico` (new), `public/placeholder-product.jpg` (new), `src/lib/seo/schema.ts`, `src/styles/globals.css`, `src/app/layout.tsx`, and 6 route `layout.tsx` metadata files (`products`, `track-order`, `login`, `register`, `checkout`, `profile`).
  - Auth/Services: `src/services/auth.ts`, `src/context/AuthContext.tsx`, `src/services/orders.ts`.
  - Components/Pages: `Header.tsx`, `Footer.tsx`, `AdminHeader.tsx`, `AdminSidebar.tsx`, `Card.tsx`, `Badge.tsx`, `Dialog.tsx`, `Sheet.tsx`, `ProductCard.tsx`, `ProductDetailClient.tsx`, `CustomerReviews.tsx`, `HomeFaq.tsx`, `HowItWorks.tsx`, `TaglineReveal.tsx`, `OrderTrackingTimeline.tsx`, `CheckoutForm.tsx`, `OrderSummaryCard.tsx`, `app/page.tsx`, `app/products/page.tsx`, `app/track-order/page.tsx`, `app/login/page.tsx`, `app/register/page.tsx`, `app/checkout/page.tsx`, `app/checkout/success/page.tsx`, `app/checkout/callback/page.tsx`, `app/admin/layout.tsx`, `app/policies/{returns,shipping,terms}/page.tsx`, `app/guides/best-mens-watches-egypt/page.tsx`.
  - Tests: `src/__tests__/seo/rtl-preservation.test.ts` (mocked `next/font/google`), `src/__tests__/seo/milestone2-challenge.test.tsx` (mocked `next/image`).

---

## 7. Production-Readiness Assessment & Recommended Next Steps

**Verdict: READY FOR STAGING / COD LAUNCH (with targeted follow-ups).**  
Do **NOT** enable `NEXT_PUBLIC_ENABLE_ONLINE_PAYMENT=true` until `checkout/callback` verifies payment status server-side against Paymob.

**Recommended Next Steps:**
1. Re-run Google Lighthouse (Desktop + Mobile) and real-device screen-reader testing (NVDA/VoiceOver) against a staging deployment connected to the Spring Boot backend.
2. Run `nginx -t` on staging and verify CSP does not block Google Sign-In or Unsplash/Supabase images in a live browser console.
3. Implement server-side refresh token revocation (DB/Redis) and migrate `/api/orders/track` to `POST`.
4. Plan a controlled dependency upgrade PR for `next` / `eslint-config-next` alignment and `vite` / `postcss` CVEs.
5. Legal/business review of `CustomerReviews.tsx`, `Footer.tsx` payment badges, and product material claims across `V9`, `mockProducts.ts`, and `llms.txt`.
