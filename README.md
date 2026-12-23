# TrueLabel AI

[![CI](https://github.com/1278Pragati/truelabel-ai/actions/workflows/ci.yml/badge.svg)](https://github.com/1278Pragati/truelabel-ai/actions/workflows/ci.yml)

TrueLabel AI is an intelligent food-label transparency backend built with Spring Boot 4.1.1 and Java 20/21. The platform enables consumers to submit photos of food packaging labels or scan barcodes to receive detailed ingredient breakdowns, verified marketing claims, nutritional analyses, rule-based dietary/safety insights, and AI-driven health evaluations.

---

## Screenshots

Screenshots live in [`docs/screenshots/`](docs/screenshots/) (placeholders below — add the PNG files to populate):

| View | Image |
|---|---|
| Scan | ![Scan page](docs/screenshots/scan.png) |
| Product Result | ![Product result](docs/screenshots/product-result.png) |
| AI Report | ![AI report](docs/screenshots/ai-report.png) |
| Chat | ![Product AI chat](docs/screenshots/chat.png) |

---

## Architecture Overview

```mermaid
flowchart TD
    Client["Client / User"] -->|POST /auth/register, /login, /refresh| AC["AuthController"]
    Client -->|GET /users/me| UC["UserController"]
    Client -->|Bearer JWT + POST /upload-image| PC["ProductController"]
    Client -->|Bearer JWT + POST /barcode/{code}| PC
    Client -->|Bearer JWT + POST /barcode/{code}/label-image| PC
    Client -->|Bearer JWT (ADMIN) + PATCH/DELETE| PC
    Client -->|Bearer JWT + POST /report| ARC["AiReportController"]
    Client -->|GET /actuator/health| ACT["Spring Actuator"]

    subgraph Security ["Spring Security 7 + OAuth2 Resource Server"]
        JWT["Nimbus HMAC-SHA256 Validator"]
        CUP["CurrentUserProvider"]
    end

    subgraph ServiceLayer ["Service Layer"]
        AS["AuthService / AuthServiceImpl"]
        US["UserService / UserServiceImpl"]
        PS["ProductService / ProductServiceImpl"]
        BLS["BarcodeLookupService / BarcodeLookupServiceImpl"]
        IS["InsightsService / InsightsServiceImpl"]
        ARS["AiReportService / AiReportServiceImpl"]
        EVS["ExtractionValidationService"]
    end

    subgraph ExternalServices ["External Services"]
        GV["Gemini Vision AI (Google Generative AI)"]
        OFF["Open Food Facts REST API"]
    end

    subgraph DataLayer ["Persistence Layer"]
        PG[("PostgreSQL 16 (Relational + JSONB)")]
        REF["Local Reference Rules (additives.json, allergens.json)"]
    end

    AC --> AS
    UC --> US
    US --> CUP
    PC --> PS
    ARC --> ARS
    PS --> BLS
    PS --> IS
    PS --> EVS
    BLS --> OFF
    PS --> GV
    ARS --> GV
    IS --> REF
    AS --> PG
    PS --> PG
    ARS --> PG
```

---

## Features

- **Authentication & User Accounts:**
  - Stateless JWT authentication via Spring Security OAuth2 Resource Server with Nimbus HMAC-SHA256 signing.
  - Fail-fast validation at startup ensuring `JWT_SECRET` is at least 32 bytes (256 bits).
  - Enforces JWT issuer (`truelabel-ai`) and audience (`truelabel-api`) validation claims.
  - Token Versioning (`tv` claim): backed by `users.token_version` with 30-second Caffeine caching; automatically invalidates active access tokens on password change, role update, or account disable.
  - Password Policy: enforces 8-character minimum with at least one letter and one number, 72-byte maximum (BCrypt limitation), rejection of top ~100 common passwords, and rejection of password identical to email address or username.
  - 15-minute access tokens and 7-day refresh tokens stored securely as SHA-256 hashes.
  - Refresh token rotation (revoking old tokens upon renewal) with pessimistic write locks for concurrency safety, automatic reuse detection (revokes all user tokens if a revoked token is presented), and scheduled daily cleanup of expired/revoked tokens (configurable via `app.refresh-token.cleanup-cron`).
  - Per-account failed login throttling (5 failed attempts per 15 minutes returns 429 `RATE_LIMITED` with `Retry-After` header without revealing account existence).
  - Constant-time login failure path: always executes BCrypt against a dummy hash when an account does not exist to prevent timing attacks.
  - Registration Enumeration Trade-off: `POST /api/v1/auth/register` returns HTTP 409 `Conflict` when an email already exists. While this permits email enumeration, it is an intentional usability decision to provide immediate clarity to consumers that their email is registered rather than creating silent confusion.
  - Logging Safeguards: raw email addresses and tokens are strictly excluded from INFO logs during registration and authentication, referencing internal `userId` only.
  - Role-based authorization: `USER` and `ADMIN` roles (`ADMIN` required for `PATCH` and `DELETE` on products).
  - Optional administrator bootstrap at application startup via `ADMIN_EMAIL` and `ADMIN_PASSWORD` (enforces &ge;12 character minimum and rejects default placeholder).
  - Configurable documentation exposure via `app.docs.public` (Swagger UI, OpenAPI, Actuator `/info` require authentication in production by default).
  - Standardized JSON 401 Unauthorized and 403 Forbidden responses matching `GlobalExceptionHandler`.
- **Per-User Scan History:**
  - Automatic scan logging every time `POST /products/upload-image` or `POST /products/barcode/{code}` returns a product (both new and deduplicated).
  - Repeat scans recorded as separate timestamped entries.
  - Strict user data isolation: users can only inspect and delete their own scans.
  - Paginated scan query endpoint (`GET /api/v1/users/me/scans`) ordered newest first with page size capped at 100.
  - Individual scan deletion (`DELETE /api/v1/users/me/scans/{scanId}`) and bulk history purge (`DELETE /api/v1/users/me/scans`).
  - Automatic cascading deletion: deleting a product removes all associated user scan history records.
- **Automated Label OCR & Entity Extraction:** Extracts ingredients, percentages, marketing claims, nutritional composition, and "may contain / traces of / made in a facility that processes" allergen warnings directly from packaging photos using Google Gemini Vision.
- **Barcode Lookup Integration & Missing/Partial Fallback:**
  - Fetches verified ingredient, nutritional data, traces (`traces_tags` mapped to `mayContain`), and declared allergens (`allergens_tags` mapped to `declared_allergens`) from Open Food Facts for UPC/EAN barcodes (trimmed and validated) using optimized field querying (`fields` parameter).
  - Robust nutrient mapping: converts energy kJ to kcal (`kJ / 4.184` rounded to 1 decimal) if kcal is missing; converts salt to sodium (`salt_g * 400 = sodium_mg`) if sodium is missing; maps `added-sugars_100g` to `addedSugarG`; stores `nova_group` in `additionalNutrients["off_nova_group"]`.
  - Language preference: prefers English descriptions (`product_name_en`, `ingredients_text_en`) over default fields when available.
  - Data-source attribution: provides `dataSource` ("Open Food Facts") and `attribution` ("Open Food Facts (ODbL)") with direct links on barcode-sourced product responses.
  - Extended 404 error contract with `errorCode: "BARCODE_NOT_FOUND"` and `suggestedAction: "UPLOAD_LABEL_IMAGE"` when not found in Open Food Facts.
  - `POST /api/v1/products/barcode/{code}/label-image`: allows consumers to provide packaging photos for missing or incomplete barcodes.
  - Non-destructive merging: supplements null/empty fields on existing `PARTIAL` barcode records without overwriting existing data.
  - Cross-source deduplication: attaches the barcode to existing hash-matched image products if a duplicate already exists without a barcode.
  - Partial unique index on PostgreSQL (`products(barcode) WHERE barcode IS NOT NULL`) with graceful concurrency collision handling.
  - Real-time computed `dataCompleteness` on every product response (`status: COMPLETE|PARTIAL`, `missingFields`, `hint`).
- **SHA-256 Content-Hash Deduplication:** Computes a SHA-256 hash over normalized product name, ingredients, and key nutrition fields to avoid duplicate product records.
- **Rule-Based Safety & Dietary Insights:**
  - **Allergen & Cross-Contamination Detection:** Flags 14 major allergen groups in ingredients and normalises "may contain / traces of" declarations to canonical allergen categories (`mayContainAllergens`). Supports FSSAI/EU "Contains: ..." and "May contain: ..." clause parsing directly from ingredient text.
  - **Plant-Based Phrase Exclusion Layer:** Dynamically configurable phrase neutralization layer (`src/main/resources/data/diet-exclusions.json`) applied before dairy, egg, and meat keyword matching, eliminating false positives for plant milks ("coconut milk", "soy milk", "almond/oat/rice/cashew milk"), plant butters ("cocoa butter", "shea butter", "peanut butter"), and vegetables ("eggplant", "butternut").
  - **Additive-Derived Allergens & Diet Flags:** Data-driven additive risk mapping (`src/main/resources/data/additive-flags.json`) for allergen-bearing and animal-derived E-numbers (e.g. E322 lecithin mapping to Soybeans unless sunflower is declared, E120 carmine and E441 gelatin triggering non-vegan/non-vegetarian, and ambiguous additives like E471, E631, E627, E920 setting VEGAN/VEGETARIAN tags to unverified/null with explicit reasons).
  - **Additive & Preservative Analysis:** Maps additive E-numbers, INS codes, and Indian parenthetical additive formats (e.g., `Acidity Regulators (INS 330, 331)`, `Emulsifiers (471, 322)`, `Colour (INS 102 & 110)`) to catalog additives and health concerns. Precompiles all regex patterns at startup.
  - **Hidden & Added Sugar Detection:** Identifies disguised forms of added sugars and plain sugar terms (`sugar`, `cane sugar`, `jaggery powder`, etc.).
  - **Dietary Tagging:** Determines suitability for Vegan, Vegetarian (pure lacto-vegetarian), Dairy-Free, Gluten-Free (properly handling gluten-free claims and oats without context), Keto (&le;10g net carbs per 100g via `NutritionNormalizer`), and Low Added Sugar (`DIABETIC_FRIENDLY` with non-medical claims).
- **Product Comparison & Deterministic Nutrition Scoring:**
  - Standardized per-100g nutrient normalization via `NutritionNormalizer`, robustly parsing declared serving sizes (e.g. `30g`, `250ml`, `1 cup (240ml)`, `2 biscuits (20g)`) and liquid detection.
  - Deterministic 0–100 nutrition scoring formula via `NutritionScorer`:
    - **Baseline:** Starts at 70 points.
    - **Solid Food UK FSA Band Penalties:** Sugar (>22.5g: -15, >5.0g: -5), Saturated Fat (>5.0g: -12, >1.5g: -4), Sodium (>600mg: -12, >120mg: -4).
    - **Liquid Drink UK FSA/FSS Band Penalties (per 100ml):** Sugar (>11.25g: -15, >2.5g: -5), Saturated Fat (>2.5g: -12, >0.75g: -4), Sodium (>600mg: -12, >120mg: -4). Flags approximate $1\text{ml} \approx 1\text{g}$ in factors.
    - **Trans Fat & Energy Density Penalties:** Trans fat (>0.5g: -15, >0g: -8), Energy density (>450 kcal: -8, >350 kcal: -4).
    - **Nutrient Bonuses:** Dietary fibre (&ge;6g: +8, &ge;3g: +4), Protein (&ge;12g: +8, &ge;6g: +4).
    - **Additive & Hidden Sugar Penalties:** -5 points per high-risk additive (concern = HIGH), -3 points per detected hidden sugar term.
    - **Confidence & Missing Data:** Computes `confidence` across 6 core nutrients (energy, sugar, saturated fat, sodium, protein, fibre):
      - `HIGH`: All 6 core nutrients present.
      - `MEDIUM`: 4–5 core nutrients present (score returned with missing nutrient warnings).
      - `LOW`: &le;3 core nutrients present or basis `UNKNOWN` &rarr; returns `score = null` and factor `"Not enough nutrition data to score"`.
    - **Clamped Range:** Strictly clamped between 0 and 100 when scored.
  - Side-by-side comparison endpoint (`GET /api/v1/products/compare?ids=1,2,3`):
    - Supports 2 to 4 distinct IDs (returns 400 for 1 ID, >4 IDs, or duplicates; 404 if any product does not exist).
    - Includes normalized nutrition, declared per-serving nutrients, rule-based insights, additives count, allergens, deterministic score with confidence level (`HIGH`, `MEDIUM`, `LOW`), `missingNutrients`, `isLiquid`, and cached `novaClass` and `healthScore` (never calls Gemini).
    - Nutrient `winners` map highlighting best products (lowest for energy, sugar, sat fat, trans fat, sodium; highest for protein, fibre; ties returned together, nulls ignored).
    - `overallRanking` sorting product IDs by nutrition score descending (null scores at the end).
  - Healthier alternatives (`GET /api/v1/products/{id}/alternatives`):
    - Requires candidate alternatives to have `confidence == HIGH` and nutrition score &ge; original score + 5.
    - Excludes candidates with `MEDIUM` or `LOW` confidence regardless of raw score.
- **Personalised Safety Verdicts (`PersonalizationService`):**
  - Evaluates products against user dietary preferences, declared allergens, medical conditions, and custom nutritional limits deterministically with zero AI/LLM calls.
  - User profiles (`user_profiles`) store declared allergens (validated against canonical `allergens.json` keys), diet preference (`NONE`, `VEGETARIAN`, `VEGAN`, `GLUTEN_FREE`, `DAIRY_FREE`, `EGGETARIAN`), health conditions (`DIABETES`, `HYPERTENSION`, `HIGH_CHOLESTEROL`), and optional user-defined `max_*` per-100g caps for sugar, sodium, and saturated fat.
  - **Deterministic Safety Rules:**
    - Declared allergen in ingredients matches profile $\rightarrow$ `AVOID`.
    - `mayContain` cross-contamination trace allergen matches profile $\rightarrow$ `CAUTION`.
    - Product diet tag is false for user's diet $\rightarrow$ `AVOID`; tag is unverified/null $\rightarrow$ `CAUTION`.
    - **DIABETES:** `CAUTION` if sugar > 5.0g/100g or hidden sugars detected; `AVOID` if sugar > 22.5g/100g or added sugar > 10.0g/100g.
    - **HYPERTENSION:** `CAUTION` if sodium > 300mg/100g; `AVOID` if sodium > 600mg/100g.
    - **HIGH_CHOLESTEROL:** `CAUTION` if saturated fat > 1.5g/100g; `AVOID` if saturated fat > 5.0g/100g; `CAUTION` if trans fat > 0.0g.
    - User-defined `max_*` limits: triggers `CAUTION` when exceeded.
    - **Data Gap Protection (`DATA_GAP` reasons with `CAUTION` severity):**
      - Emitted when: the user has allergens/diet and ingredients are empty; an active condition (`DIABETES`, `HYPERTENSION`, `HIGH_CHOLESTEROL`) or custom threshold needs a nutrient that is null; or nutrition basis is `UNKNOWN`.
      - Every `DATA_GAP` reason message explicitly names what is missing and why it matters (e.g., `"Ingredients list is missing; cannot verify allergen safety"`, `"Sugar data is missing for DIABETES evaluation"`).
    - **Verdict Precedence:**
      - `AVOID` > `CAUTION` (including `DATA_GAP`) > `UNKNOWN` (nothing to evaluate AND nothing declared by the user) > `SAFE`.
      - `SAFE` is permitted only when every check the user's profile requires could actually be evaluated.
    - **Evaluation Confidence & Data Gaps:**
      - `confidence`: `HIGH` (all required data present), `MEDIUM` (some nutrients missing), `LOW` (ingredients missing or nutrition basis unknown).
      - `dataGaps`: Itemized list of missing fields and unverified data points.
    - **Data Completeness Requirements (`DataCompleteness`):**
      - `COMPLETE` requires `ingredients` AND `energyKcal` AND `sugar`, `saturated fat`, `sodium`, `protein`, `carbohydrates`, and `total fat` (each missing nutrient listed in `missingFields`).
      - `allergenInfoVerified` boolean is `true` only when ingredients are present.
      - Serving size alone (such as Open Food Facts default `"100g"`) does not count as having composition values.
    - **Frontend Display (`app-verdict-banner`):**
      - Renders `DATA_GAP` in amber styling (`bg-amber-50`, `text-amber-900`) with `"Not enough data to confirm"`.
      - Displays dynamic confidence badge (`HIGH`, `MEDIUM`, `LOW`).
      - Guarantees the banner never renders a green "Safe" state when confidence is `LOW`.
    - Every reason message explicitly reports the `actual:` value and `threshold:` (or details missing data).
    - Includes regulatory disclaimer: `"Informational only, not medical advice."`.
- **AI Health Reports:**
  - Health score calculation (0–100 scale).
  - NOVA food processing classification (Group 1–4).
  - Marketing claim verification verdicts (Verified, Misleading, False, Unverified).
  - Red flags highlighting high sugar, trans fats, sodium, or harmful additives.
  - Built-in caching with optional `force=true` regeneration.
- **Hybrid RAG Retrieval (`ai/rag`):**
  - Loads **337 knowledge chunks** into an in-memory index at startup: 16 food-label guideline chunks (`knowledge/food-label-guidelines.json`), 307 additive entries (`data/additives.json`), and 14 allergen groups (`data/allergens.json`).
  - Combines three retrieval channels fused with Reciprocal Rank Fusion (RRF, `k = 60`):
    1. **Exact lookup:** Word-boundary dictionary matching for additive E/INS codes, ingredient aliases, and regional allergen terms (highest priority).
    2. **BM25 lexical scoring:** Tokenized TF-IDF ranking (`k1 = 1.5`, `b = 0.75`, weight `1.0`).
    3. **Vector cosine similarity:** Dense embeddings (weight `0.85`, min similarity `0.08`) via `HybridEmbeddingProvider`, defaulting to offline 384-dim `LocalHashEmbeddingProvider` (`RAG_EMBEDDING_PROVIDER=local`) with optional Gemini `batchEmbedContents` (`RAG_EMBEDDING_PROVIDER=gemini`) and automatic fallback to local hash vectors on error.
  - Injects top-K retrieved chunks inside `<RETRIEVED_KNOWLEDGE>` delimiters with `[SRC:<id>]` citations for AI reports and product chat.
- **Guardrails Layer (`ai/guardrails`):**
  - `InputGuardrailService` validates chat questions and sanitizes untrusted label fields: strips control characters and delimiter tags, blocks prompt-injection/role-override attempts, blocks clinical diagnosis/prescribing requests, and intercepts medical emergency queries with a refusal directing users to seek immediate help.
  - `OutputGuardrailService` checks chat replies and report text: blocks credential/secret-like patterns and prompt delimiter leakage, blocks prohibited medical/cure/dosing claims, catches allergen denials contradicting deterministic `InsightsService` detections, strips fabricated `[SRC:...]` citations not in the retrieved context, and flags unknown E/INS additive codes.
- **Production Foundations:**
  - Spring Boot Actuator with liveness and readiness health probes.
  - OpenAPI 3.0 / Swagger UI documentation at `/swagger-ui.html` with Bearer token authorization support.
  - Configurable CORS support via Spring Security (`CORS_ALLOWED_ORIGINS`) with exposed headers `Retry-After` and `X-RateLimit-Remaining`, supporting methods `GET, POST, PUT, PATCH, DELETE, OPTIONS` and headers `Authorization, Content-Type, Accept`.
  - In-memory Caffeine Token-Bucket Rate Limiting (extensible `RateLimiter` interface for future Redis backing) protecting paid Gemini and Open Food Facts quotas:
    - **EXPENSIVE tier:** 10 requests/min and 100 requests/day per authenticated user (`POST /products/upload-image`, `POST /products/barcode/*`, `POST /products/*/report`, `POST /products/url/**`, `GET /products/*/alternatives`).
    - **AUTH tier:** 10 requests/min per IP (`/api/v1/auth/**`).
    - **DEFAULT tier:** 120 requests/min per user (all other API endpoints).
    - Returns HTTP 429 Too Many Requests with `Retry-After`, `X-RateLimit-Remaining: 0`, and `errorCode: "RATE_LIMITED"`.
  - Anti-SSRF and DNS-Rebinding Protection: Pre-resolves and validates target IP addresses against private/reserved ranges and numeric IP representations, routing HTTP client traffic exclusively through verified addresses while retaining TLS SNI and Host header integrity.
  - Multi-stage Dockerfile running non-root container on Java 21 LTS runtime.
  - Frontend security headers (HSTS, CSP, X-Frame-Options, X-Content-Type-Options, Referrer-Policy, Permissions-Policy) via Nginx.
  - Docker Compose orchestration with PostgreSQL 16 healthchecks.

---

## API Endpoints

| HTTP Method | Path | Access | Summary | Description |
|---|---|---|---|---|
| `POST` | `/api/v1/auth/register` | Public | Register user | Creates account (`USER` role) and returns JWT access + refresh tokens. |
| `POST` | `/api/v1/auth/login` | Public | Log in user | Authenticates credentials and returns access token (15 min) + refresh token (7 days). |
| `POST` | `/api/v1/auth/refresh` | Public | Refresh token | Validates and rotates refresh token, issuing new access & refresh tokens. |
| `POST` | `/api/v1/auth/logout` | Authenticated | Log out user | Revokes the provided refresh token. |
| `POST` | `/api/v1/auth/forgot-password` | Public | Request password reset | Sends a single-use 30-minute reset link (always returns 202 Accepted). |
| `POST` | `/api/v1/auth/reset-password` | Public | Reset password | Updates password using reset token and revokes active sessions. |
| `POST` | `/api/v1/auth/verify-email` | Public | Verify email address | Marks user email verified using a single-use verification token. |
| `POST` | `/api/v1/auth/resend-verification` | Authenticated | Resend verification email | Dispatches a fresh verification email if the user is not yet verified. |
| `GET` | `/api/v1/users/me` | Authenticated | Current user | Retrieves authenticated user profile and assigned role. |
| `GET` | `/api/v1/users/me/export` | Authenticated | Export user data | Exports account details, health profile, and scan history as JSON (password hash excluded). |
| `DELETE` | `/api/v1/users/me` | Authenticated | Delete account | Permanently deletes user account, profile, scans, and tokens, and anonymizes audit logs (requires current password). |
| `POST` | `/api/v1/users/me/password` | Authenticated | Change password | Validates current password, updates password hash, increments token version, and revokes refresh tokens. |
| `GET` | `/api/v1/users/me/profile` | Authenticated | User health profile | Retrieves dietary preferences, declared allergens, conditions, and custom nutrient thresholds (returns defaults if none exists). |
| `PUT` | `/api/v1/users/me/profile` | Authenticated | Update health profile | Updates or creates user dietary preferences, declared allergens (validated against `allergens.json`), conditions, and thresholds. |
| `GET` | `/api/v1/users/me/scans` | Authenticated | User scan history | Paginated list of products scanned by current user (`page`, `size`), newest first. |
| `DELETE` | `/api/v1/users/me/scans/{scanId}` | Authenticated | Delete scan | Permanently deletes an individual scan record belonging to current user. |
| `DELETE` | `/api/v1/users/me/scans` | Authenticated | Clear scan history | Clears all scan history records for current user. |
| `POST` | `/api/v1/products/upload-image` | Authenticated | Upload label image | Uploads food label photo (field: `image`), runs Gemini Vision OCR, and saves product. |
| `POST` | `/api/v1/products/barcode/{code}` | Authenticated | Process barcode | Fetches product from Open Food Facts by barcode and saves/deduplicates product. |
| `POST` | `/api/v1/products/barcode/{code}/label-image` | Authenticated | Complete barcode via label image | Submits label image for missing/partial barcode product, non-destructively merges or creates product. |
| `POST` | `/api/v1/products/{id}/label-images` | Authenticated | Supplement product label images | Uploads 1 to 5 food label photos and merges extracted ingredients, claims, allergens, and nutrition facts into an existing product. |
| `POST` | `/api/v1/products/url` | Authenticated | Create product from URL | Fetches a product web page with SSRF protection, extracts product data using Gemini, and saves or deduplicates it. |
| `GET` | `/api/v1/products/compare` | Authenticated | Compare products | Compares 2 to 4 products side-by-side with normalized nutrition, deterministic score, nutrient winners, and overall ranking. |
| `GET` | `/api/v1/products` | Authenticated | List products | Paginated and filtered search of catalogued products (`name`, `inputType`, `page`, `size`, `sort`). |
| `GET` | `/api/v1/products/{id}` | Authenticated | Get product | Retrieves complete product details by ID. |
| `GET` | `/api/v1/products/{id}/insights` | Authenticated | Product insights | Returns allergens, flagged additives, hidden sugars, and dietary tags. |
| `GET` | `/api/v1/products/{id}/personalized-insights` | Authenticated | Personalized insights | Computes personalized safety verdict (`SAFE`, `CAUTION`, `AVOID`, `UNKNOWN`) against authenticated user profile with itemized reasons. |
| `GET` | `/api/v1/products/{id}/alternatives` | Authenticated | Suggest alternatives | Suggests healthier food alternatives within the same category beating original score by &ge;5, filtered against user profile. |
| `PATCH` | `/api/v1/products/{id}` | **ADMIN only** | Update product | Partially updates product fields (name, ingredients, claims, composition). |
| `DELETE` | `/api/v1/products/{id}` | **ADMIN only** | Delete product | Permanently deletes a product and associated AI reports. |
| `POST` | `/api/v1/products/{productId}/report` | Authenticated | Generate report | Generates or returns cached AI health assessment report. |
| `GET` | `/api/v1/products/{productId}/report` | Authenticated | Get report | Retrieves existing AI health assessment report for product. |
| `POST` | `/api/v1/products/{productId}/chat` | Authenticated | Product AI chat | Answers a user's question about a product using label facts, hybrid RAG context, and input/output guardrails. |
| `GET` | `/actuator/health` | Public | Health status | Application health status (`UP`), probes (`/liveness`, `/readiness`). |
| `GET` | `/actuator/info` | Configurable | App info | Application metadata and build info (Public when `app.docs.public=true`, else Authenticated). |
| `GET` | `/swagger-ui.html` | Configurable | Swagger UI | Interactive API documentation (Public when `app.docs.public=true`, else Authenticated). |
| `GET` | `/v3/api-docs` | Configurable | OpenAPI Spec | Raw OpenAPI 3.0 JSON specification (Public when `app.docs.public=true`, else Authenticated). |

---

## Environment Variables

| Variable | Description | Default Value | Required |
|---|---|---|---|
| `DB_URL` | JDBC connection URL for PostgreSQL database | `jdbc:postgresql://localhost:5432/truelabel_db` | Yes |
| `DB_USERNAME` | PostgreSQL username | `postgres` | Yes |
| `DB_PASSWORD` | PostgreSQL password | `postgres` | Yes |
| `JWT_SECRET` | HMAC-SHA256 secret key for signing JWTs (must be >= 32 bytes) | None | **Yes (Fails fast if missing or < 32 bytes)** |
| `AUTH_COOKIE_REFRESH` | Issue HttpOnly refresh-token cookies on auth responses for browser clients | `true` | No |
| `AUTH_COOKIE_SECURE` | Set `Secure` flag on refresh-token cookies (requires HTTPS or `localhost`) | `true` | No |
| `MAIL_ENABLED` | Enable live SMTP email delivery via `SmtpMailSender` (falls back to `LoggingMailSender` when `false`) | `false` | No |
| `FRONTEND_BASE_URL` | Base URL used in password reset and email verification links | `http://localhost:4200` | No |
| `SMTP_HOST` | SMTP server hostname (required when `MAIL_ENABLED=true`) | None | Conditional |
| `SMTP_PORT` | SMTP server port | `587` | No |
| `SMTP_USERNAME` | SMTP authentication username | None | No |
| `SMTP_PASSWORD` | SMTP authentication password | None | No |
| `MAIL_FROM` | Sender email address for transactional emails | `no-reply@truelabel.ai` | No |
| `ADMIN_EMAIL` | Initial administrator email for optional bootstrap | None | No |
| `ADMIN_PASSWORD` | Initial administrator password for optional bootstrap (min 12 chars, cannot be placeholder) | None | No |
| `DEMO_MODE` | When `true`, creates demo user (`demo@truelabel.app`) and seeds 5 sample products with scan history on startup | `false` | No |
| `CORS_ALLOWED_ORIGINS` | Comma-separated list of allowed origins for Cross-Origin Resource Sharing | `http://localhost:4200,http://localhost:5173,http://localhost:3000` | No |
| `RATE_LIMIT_ENABLED` | Master toggle to enable or disable rate limiting | `true` | No |
| `RATE_LIMIT_TRUST_PROXY` | Whether to trust `X-Forwarded-For` header for client IP resolution | `false` | No |
| `RATE_LIMIT_TRUSTED_PROXY_HOPS` | Number of trusted proxy hops from right in `X-Forwarded-For` header | `1` | No |
| `APP_DOCS_PUBLIC` | Whether Swagger UI, OpenAPI spec, and Actuator info are publicly accessible | `false` | No |
| `GEMINI_API_KEY` | Google Gemini API key for OCR and reports | None | Yes |
| `GEMINI_API_URL` | Google Gemini API endpoint | `https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent` | No |
| `gemini.api.connect-timeout-ms` | Connect timeout for Gemini API calls in ms | `5000` | No |
| `gemini.api.read-timeout-ms` | Read timeout for Gemini API calls in ms | `60000` | No |
| `OFF_CONTACT` | Contact header sent in requests to Open Food Facts | `support@truelabel.ai` | No |
| `openfoodfacts.connect-timeout-ms` | Connect timeout for Open Food Facts API calls in ms | `3000` | No |
| `openfoodfacts.read-timeout-ms` | Read timeout for Open Food Facts API calls in ms | `8000` | No |

---

## How to Run

### Prerequisites
- JDK 20 or JDK 21
- PostgreSQL 16 (if running locally without Docker)
- Docker & Docker Compose (for containerized execution)
- Google Gemini API key

---

### Demo Account (`DEMO_MODE=true`)

To let reviewers explore Scan History and Product Comparison immediately without scanning labels first, you can enable the optional startup seeder:

```bash
DEMO_MODE=true
```

When enabled, `DemoAccountBootstrapRunner` idempotently:
- Creates a `USER` account: **`demo@truelabel.app`** / **`DemoUser2026!`** (marked email-verified).
- Seeds 5 golden fixture products copied from `src/test/resources/golden/products/` (`full_data_safe`, `full_data_unsafe`, `indian_label_ins`, `plant_milk_product`, and `cocoa_butter_chocolate`) into `src/main/resources/demo/products/`.
- Adds 5 scan history records for the demo user so `/history` and `/compare` are populated immediately.

`DEMO_MODE` defaults to `false` and is **not** enabled in `render.yaml`; enable it only if you explicitly set the `DEMO_MODE=true` environment variable.

---

### Running with Docker Compose (Recommended)

1. Clone repository and copy `.env.example` to `.env`:
   ```bash
   cp .env.example .env
   ```
2. Edit `.env` and set your secrets:
   ```bash
   GEMINI_API_KEY=your_actual_gemini_api_key
   JWT_SECRET=your_super_secret_jwt_key_at_least_32_characters_long
   ADMIN_EMAIL=admin@truelabel.ai
   ADMIN_PASSWORD=ChangeMeToAStrongAdminPass99!
   ```
3. Build and launch containers:
   ```bash
   docker compose up --build
   ```
4. Verify health:
   ```bash
   curl http://localhost:8080/actuator/health
   ```
5. Access Swagger UI:
   Open [http://localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html) in your browser.

---

### Running Locally with Maven

1. Ensure PostgreSQL is running on port `5432` with database `truelabel_db`:
   ```bash
   createdb truelabel_db
   ```
2. Set environment variables:
   ```bash
   export DB_URL=jdbc:postgresql://localhost:5432/truelabel_db
   export DB_USERNAME=postgres
   export DB_PASSWORD=postgres
   export JWT_SECRET=your_super_secret_jwt_key_at_least_32_characters_long
   export GEMINI_API_KEY=your_gemini_api_key
   ```
3. Run migrations and start the application:
   ```bash
   ./mvnw spring-boot:run
   ```
4. Run tests (unit and integration tests):
   ```bash
   ./mvnw test
   ```
   > **Note:** Requires a running PostgreSQL instance on `localhost:5432` with database `truelabel_test_db`, as Spring Boot `*IntegrationTest` classes run under Surefire.
5. Run full integration verification with Testcontainers and generate JaCoCo coverage report:
   ```bash
   ./mvnw verify
   ```
   - Tests (`*Test.java`, including `*IntegrationTest.java`) are executed by `maven-surefire-plugin`.
   - End-to-end integration tests (`*IT.java`) are executed by `maven-failsafe-plugin` using Testcontainers PostgreSQL (`@ServiceConnection`) when Docker is available or a local PostgreSQL test database (`truelabel_test_db`).
   - The JaCoCo HTML coverage report is generated at `target/site/jacoco/index.html`.

---

## Example cURL Commands

### 1. Register a New User Account
```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{
    "email": "user@example.com",
    "password": "Password123",
    "displayName": "Jane Doe"
  }'
```

### 2. Log In
```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "user@example.com",
    "password": "Password123"
  }'
```

### 3. Rotate Refresh Token
```bash
curl -X POST http://localhost:8080/api/v1/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{
    "refreshToken": "your_refresh_token_here"
  }'
```

### 4. Log Out
```bash
curl -X POST http://localhost:8080/api/v1/auth/logout \
  -H "Authorization: Bearer <your_access_token>" \
  -H "Content-Type: application/json" \
  -d '{
    "refreshToken": "your_refresh_token_here"
  }'
```

### 5. Get Current User Profile
```bash
curl -X GET http://localhost:8080/api/v1/users/me \
  -H "Authorization: Bearer <your_access_token>"
```

### 6. Get Current User Health & Dietary Profile
Retrieves declared allergens, dietary preferences, health conditions, and custom per-100g nutrient caps (returns defaults if not yet set):
```bash
curl -X GET http://localhost:8080/api/v1/users/me/profile \
  -H "Authorization: Bearer <your_access_token>"
```

### 7. Update User Health & Dietary Profile
Updates or creates the profile for the authenticated user. Allergens are validated against `allergens.json` keys:
```bash
curl -X PUT http://localhost:8080/api/v1/users/me/profile \
  -H "Authorization: Bearer <your_access_token>" \
  -H "Content-Type: application/json" \
  -d '{
    "allergens": ["Peanuts", "Gluten"],
    "dietPreference": "VEGETARIAN",
    "conditions": ["DIABETES", "HYPERTENSION"],
    "maxSugarGPer100g": 10.0,
    "maxSodiumMgPer100g": 400.0,
    "maxSatFatGPer100g": 3.0
  }'
```

### 8. Get Current User Scan History
```bash
curl -X GET "http://localhost:8080/api/v1/users/me/scans?page=0&size=20" \
  -H "Authorization: Bearer <your_access_token>"
```

### 9. Delete an Individual Scan Record
```bash
curl -X DELETE http://localhost:8080/api/v1/users/me/scans/1 \
  -H "Authorization: Bearer <your_access_token>"
```

### 10. Clear Entire Scan History
```bash
curl -X DELETE http://localhost:8080/api/v1/users/me/scans \
  -H "Authorization: Bearer <your_access_token>"
```

### 11. Upload Food Label Image
```bash
curl -X POST http://localhost:8080/api/v1/products/upload-image \
  -H "Authorization: Bearer <your_access_token>" \
  -F "image=@/path/to/label.jpg;type=image/jpeg"
```

### 12. Lookup Product by Barcode
```bash
curl -X POST http://localhost:8080/api/v1/products/barcode/737628064502 \
  -H "Authorization: Bearer <your_access_token>"
```

### 13. Barcode Not Found Error Contract (404)
When a barcode cannot be located in Open Food Facts, the API returns HTTP 404 with an actionable `suggestedAction`:
```json
{
  "timestamp": "2026-10-26T09:30:00",
  "status": 404,
  "error": "Not Found",
  "message": "Barcode not found in Open Food Facts: 737628064502",
  "errorCode": "BARCODE_NOT_FOUND",
  "path": "/api/v1/products/barcode/737628064502",
  "suggestedAction": "UPLOAD_LABEL_IMAGE"
}
```

### 14. Complete Missing or Partial Barcode via Packaging Label Image
If a barcode was missing in Open Food Facts or has partial data, upload a packaging photo to complete it:
```bash
curl -X POST http://localhost:8080/api/v1/products/barcode/737628064502/label-image \
  -H "Authorization: Bearer <your_access_token>" \
  -F "image=@/path/to/label.jpg;type=image/jpeg"
```
- If the barcode already exists and is `COMPLETE`, returns 200 OK without re-running OCR.
- If the barcode exists and is `PARTIAL`, extracts label data and performs a non-destructive merge (never overwriting existing values).
- If the content hash matches an existing product without a barcode, attaches the barcode to that product.
- Otherwise, creates a new product with `inputType = IMAGE` and the barcode set.

### 15. Data Completeness in Product Response
Every product response includes a dynamic `dataCompleteness` object:
```json
{
  "id": 1,
  "productName": "Oat Milk Barista Edition",
  "barcode": "737628064502",
  "inputType": "BARCODE",
  "dataCompleteness": {
    "status": "PARTIAL",
    "missingFields": ["composition"],
    "hint": "Product data is incomplete (missing: composition). Submit a packaging label photo to POST /api/v1/products/barcode/737628064502/label-image to complete this product."
  }
}
```

### 16. Compare Products Side-by-Side (2 to 4 Products)
Compares 2 to 4 products side-by-side using standardized per-100g nutritional metrics, deterministic 0–100 nutrition scores, allergen lists, additives, and nutrient winner highlights:
```bash
curl -X GET "http://localhost:8080/api/v1/products/compare?ids=1,2,3" \
  -H "Authorization: Bearer <your_access_token>"
```

#### Deterministic Nutrition Scoring Formula:
The score evaluates product composition strictly per 100g (or per 100ml for liquids), penalizing risk factors and rewarding positive nutrients:
- **Baseline:** Starts at 70 points.
- **UK FSA Traffic-Light Band Penalties:**
  - **Foods (Solid):**
    - Total Sugar: >22.5g (-15 pts), >5.0g (-5 pts)
    - Saturated Fat: >5.0g (-12 pts), >1.5g (-4 pts)
    - Sodium: >600mg (-12 pts), >120mg (-4 pts)
  - **Drinks (Liquid, per 100ml):**
    - Total Sugar: >11.25g (-15 pts), >2.5g (-5 pts)
    - Saturated Fat: >2.5g (-12 pts), >0.75g (-4 pts)
    - Sodium: >600mg (-12 pts), >120mg (-4 pts)
    - Evaluated with $1\text{ml} \approx 1\text{g}$ liquid approximation noted in factors.
- **Trans Fat & Energy Density Penalties:**
  - Trans Fat: >0.5g (-15 pts), >0.0g (-8 pts)
  - Energy Density: >450 kcal (-8 pts), >350 kcal (-4 pts)
- **Nutrient Bonuses:**
  - Dietary Fibre: &ge;6.0g (+8 pts), &ge;3.0g (+4 pts)
  - Protein: &ge;12.0g (+8 pts), &ge;6.0g (+4 pts)
- **Additives & Hidden Sugars Penalties:**
  - -5 points per high-risk additive (`concern = HIGH`)
  - -3 points per detected hidden sugar term
- **Confidence Levels & Data Quality:**
  - Evaluates 6 core nutrients (`energy`, `sugar`, `saturated fat`, `sodium`, `protein`, `fibre`).
  - `HIGH`: All 6 core nutrients present.
  - `MEDIUM`: 4–5 core nutrients present (score computed, missing nutrients flagged in factors and response).
  - `LOW`: &le;3 core nutrients present or basis `UNKNOWN` &rarr; returns `score = null`, confidence `LOW`, and factor `"Not enough nutrition data to score"`.
- **Clamping:** Score strictly clamped between 0 and 100 when computed.

#### Example Comparison Response:
```json
{
  "products": [
    {
      "id": 1,
      "name": "Organic Granola",
      "barcode": "111111982731",
      "normalizedNutrition": {
        "basis": "CONVERTED_FROM_SERVING",
        "energyKcal": 400.0,
        "proteinG": 12.0,
        "totalSugarG": 10.0,
        "saturatedFatG": 2.0,
        "transFatG": 0.0,
        "fibreG": 8.0,
        "sodiumMg": 200.0
      },
      "perServingNutrition": {
        "servingSize": "50g",
        "energyKcal": 200.0,
        "proteinG": 6.0,
        "totalSugarG": 5.0,
        "saturatedFatG": 1.0,
        "transFatG": 0.0,
        "fibreG": 4.0,
        "sodiumMg": 100.0
      },
      "nutritionScore": {
        "score": 77,
        "confidence": "HIGH",
        "missingNutrients": [],
        "isLiquid": false,
        "contributingFactors": [
          "Baseline score: 70 pts",
          "Moderate sugar (10.0g/100g > 5.0g): -5 pts",
          "Moderate saturated fat (2.0g/100g > 1.5g): -4 pts",
          "High energy density (400.0 kcal/100g > 350 kcal): -4 pts",
          "High protein (12.0g/100g >= 12g): +8 pts",
          "High fibre (8.0g/100g >= 6g): +8 pts"
        ]
      },
      "allergens": ["TREE_NUTS"],
      "additiveCount": 0,
      "hiddenSugars": [],
      "novaClass": 3,
      "healthScore": 84
    }
  ],
  "winners": {
    "energy": [1],
    "sugar": [1, 3],
    "satFat": [3],
    "saturatedFat": [3],
    "transFat": [1, 3],
    "sodium": [3],
    "protein": [3],
    "fibre": [1]
  },
  "overallRanking": [1, 3, 2]
}
```

### 17. List Products
```bash
curl -X GET "http://localhost:8080/api/v1/products?name=granola&page=0&size=10" \
  -H "Authorization: Bearer <your_access_token>"
```

### 18. Get Product Details by ID
```bash
curl -X GET http://localhost:8080/api/v1/products/1 \
  -H "Authorization: Bearer <your_access_token>"
```

### 19. Get Rule-Based Safety Insights
```bash
curl -X GET http://localhost:8080/api/v1/products/1/insights \
  -H "Authorization: Bearer <your_access_token>"
```

### 20. Get Personalized Product Safety Verdict
Evaluates product safety against the authenticated user's dietary preferences, declared allergens, health conditions, and custom nutrient thresholds without making AI calls:
```bash
curl -X GET http://localhost:8080/api/v1/products/1/personalized-insights \
  -H "Authorization: Bearer <your_access_token>"
```

Example response:
```json
{
  "verdict": "AVOID",
  "reasons": [
    {
      "type": "ALLERGEN",
      "severity": "AVOID",
      "message": "Contains declared allergen 'Peanuts' (actual: present in ingredients, threshold: 0 Peanuts)"
    },
    {
      "type": "CONDITION",
      "severity": "CAUTION",
      "message": "Moderate sugar for DIABETES: 12.0g/100g (actual: 12.0g/100g, threshold: <= 5.0g/100g)"
    }
  ],
  "matchedAllergens": ["Peanuts"],
  "mayContainMatches": [],
  "dietConflicts": [],
  "disclaimer": "Informational only, not medical advice."
}
```

### 21. Partially Update Product (Requires ADMIN Role)
```bash
curl -X PATCH http://localhost:8080/api/v1/products/1 \
  -H "Authorization: Bearer <your_admin_access_token>" \
  -H "Content-Type: application/json" \
  -d '{
    "productName": "Organic Almond Granola Clusters"
  }'
```

### 22. Delete Product (Requires ADMIN Role)
```bash
curl -X DELETE http://localhost:8080/api/v1/products/1 \
  -H "Authorization: Bearer <your_admin_access_token>"
```

### 23. Generate AI Health Report
Generates an on-demand AI transparency and marketing claim evaluation using Gemini:
- **Role & Scope:** Gemini acts as an objective food-label analyst (not a clinician), evaluating claims strictly against declared nutritional facts and ingredients. Medical advice, treatments, and diagnoses are strictly forbidden.
- **Deterministic Grounding:** Verified facts (automated deterministic `NutritionScore`, flagged additives, hidden sugars, declared allergens, and missing data gaps) are injected into the prompt as ground truth that the model cannot contradict.
- **Untrusted Label Isolation:** Raw label text is stripped of non-printable control characters, length-capped, and wrapped in strict `<UNTRUSTED_LABEL_DATA>` boundaries with instructions to ignore prompt injection directives.
- **Strict Output Validation:** Response is strictly validated (`healthScore` integer 0–100, `novaClass` integer 1–4, `transparencySummary` &le; 1600 characters, `redFlags` &le; 10 items of &le; 280 characters, and verdicts in `VERIFIED`, `MISLEADING`, `FALSE`, `UNVERIFIABLE`). Invalid responses trigger one automatic retry before raising `AiServiceException`.
- **Informational Disclaimer:** Every response includes `"disclaimer": "AI-generated, informational only, not medical advice."`, prominently displayed in the frontend.
- **Force Regeneration Rate Limiting:** `POST /products/{id}/report?force=true` permits regeneration at most once per 10 minutes per user per product. Subsequent force calls within the 10-minute window return the existing cached report with header `X-Report-Regeneration-Throttled: true` and payload field `"regenerationThrottled": true`.
- **UI Labeling:** The UI separates the deterministic nutrition score from the AI health score, labeling the latter as "AI estimate".

```bash
curl -X POST http://localhost:8080/api/v1/products/1/report \
  -H "Authorization: Bearer <your_access_token>"

# Force regeneration (rate-limited to 1 request per 10 minutes per product per user):
curl -X POST "http://localhost:8080/api/v1/products/1/report?force=true" \
  -H "Authorization: Bearer <your_access_token>"
```

### 24. Get Existing AI Health Report
```bash
curl -X GET http://localhost:8080/api/v1/products/1/report \
  -H "Authorization: Bearer <your_access_token>"
```

### 25. Actuator Health Probes & Info
```bash
curl http://localhost:8080/actuator/health
curl http://localhost:8080/actuator/health/liveness
curl http://localhost:8080/actuator/health/readiness
curl http://localhost:8080/actuator/info
```

### 26. OpenAPI Specification & Swagger UI
```bash
curl http://localhost:8080/v3/api-docs
curl -I http://localhost:8080/swagger-ui.html
```

### 27. CORS Preflight Check
```bash
curl -i -X OPTIONS http://localhost:8080/api/v1/products \
  -H "Origin: http://localhost:5173" \
  -H "Access-Control-Request-Method: POST" \
  -H "Access-Control-Request-Headers: Authorization, Content-Type, Accept"
```

### 28. Rate Limiting Response Headers & Error Body
When limits are exceeded, the API returns HTTP 429:
```http
HTTP/1.1 429 Too Many Requests
Content-Type: application/json
Retry-After: 42
X-RateLimit-Remaining: 0

{
  "timestamp": "2026-10-25T22:00:00",
  "status": 429,
  "error": "Too Many Requests",
  "message": "Rate limit exceeded. Please try again later.",
  "errorCode": "RATE_LIMITED",
  "path": "/api/v1/products/upload-image"
}
```

### 29. Suggest Healthier Product Alternatives
Finds healthier products within the same food category whose deterministic nutrition score beats the original product by at least 5 points. Candidates are drawn from the local catalog first (matching `category_normalized`, requiring complete data, and capped at 200 items), supplemented with Open Food Facts search candidates when needed. Automatically filters candidates against the authenticated user's dietary preferences and declared allergens (filtering out `AVOID` verdicts), caching nutrition scores and applying 10-minute negative caching for OFF misses. Never invokes Gemini API.

```bash
curl -X GET "http://localhost:8080/api/v1/products/1/alternatives?limit=5" \
  -H "Authorization: Bearer <your_access_token>"
```

Response Example:
```json
{
  "originalProductId": 1,
  "category": "breakfast cereals",
  "originalNutritionScore": 52,
  "alternatives": [
    {
      "id": 4,
      "productName": "Organic Rolled Oats",
      "barcode": "3017620422003",
      "source": "LOCAL_CATALOG",
      "nutritionScore": 88,
      "scoreDifference": 36,
      "reasons": [
        "42% less sugar per 100g",
        "2.1g more fibre per 100g",
        "50% less saturated fat per 100g"
      ],
      "normalizedNutrition": {
        "energyKcal": 370.0,
        "proteinG": 13.0,
        "carbohydratesG": 58.0,
        "totalSugarG": 1.2,
        "saturatedFatG": 1.1,
        "sodiumMg": 10.0,
        "fibreG": 9.5,
        "basis": "PER_100G_ORIGINAL"
      }
    }
  ],
  "filteredOutCount": 0,
  "message": null
}
```

### 30. Create Product from Web Page URL (InputType.URL)
Fetches a publicly accessible e-commerce food product web page with robust Server-Side Request Forgery (SSRF) validation, parses structured metadata (title, meta description, JSON-LD `Product`/`NutritionInformation`, and cleaned visible text), extracts product data using Gemini AI, and deduplicates against the catalog by canonical URL and content hash.

**Rate Limiting & Security:**
- Classified as `EXPENSIVE` tier (10 requests/min, 100 requests/day).
- Comprehensive SSRF defense:
  - Allowed schemes: `http` and `https` only (no embedded credentials, max length 2048).
  - DNS resolution rejects loopback (`127.0.0.1`, `::1`), private networks (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`), link-local / cloud metadata (`169.254.169.254`, `fe80::/10`), `0.0.0.0`, multicast, and IPv4-mapped IPv6.
  - Follows redirects manually (max 3 hops), re-validating security at every hop.
  - Timeouts: 5s connect, 10s read; maximum response body 2 MB; Content-Type must be `text/html`.
- Returns `201 Created` for new products, `200 OK` for deduplicated products (by canonical URL or content hash).
- Records user scan history with source `URL`.

```bash
curl -X POST http://localhost:8080/api/v1/products/url \
  -H "Authorization: Bearer <your_access_token>" \
  -H "Content-Type: application/json" \
  -d '{
    "url": "https://example.com/products/millet-noodles?utm_source=ad#nutrition"
  }'
```

Response Example:
```json
{
  "id": 15,
  "productName": "Healthy Millet Noodles",
  "inputType": "URL",
  "barcode": null,
  "sourceUrl": "https://example.com/products/millet-noodles",
  "category": "instant noodles",
  "ingredients": [
    {
      "name": "Foxtail Millet Flour",
      "percentage": 60.0,
      "orderIndex": 1
    },
    {
      "name": "Whole Wheat Flour",
      "percentage": 40.0,
      "orderIndex": 2
    }
  ],
  "claims": [
    {
      "text": "High in Protein",
      "category": "PROTEIN"
    }
  ],
  "composition": {
    "servingSize": "100g",
    "energyKcal": 350.0,
    "proteinG": 11.0,
    "carbohydratesG": 70.0,
    "totalSugarG": 1.0,
    "addedSugarG": 0.0,
    "totalFatG": 2.0,
    "saturatedFatG": 0.5,
    "transFatG": 0.0,
    "fibreG": 6.0,
    "sodiumMg": 180.0
  },
  "mayContain": ["soy", "mustard"],
  "dataCompleteness": {
    "status": "COMPLETE",
    "missingFields": [],
    "hint": null
  }
}
```

---

## Frontend (Angular Web App)

The TrueLabel AI frontend is a modern Angular Single Page Application located in `/frontend`.

### Architecture & Technology Stack
- **Framework:** Angular 21 (standalone components only, signals for state, built-in `@if` / `@for` / `@switch` control flow, functional guards and interceptors, `ChangeDetectionStrategy.OnPush`).
- **Styling & Design Tokens:** Tailwind CSS v4 with custom `@theme` variables, dark mode support via Tailwind and CSS variables, and Angular CDK (a11y focus trap, overlay).
- **Forms:** Typed Reactive Forms with custom validators matching backend validation rules.
- **Testing:** Vitest test runner with comprehensive unit and component testing across core utilities, guards, interceptors, services, and feature components.

### Prerequisites
- Node.js `v24 LTS` (`>=24.0.0`)
- npm `11.0+`

### Installation & Development
```bash
cd frontend
npm install

# Start development server on http://localhost:4200
npm start
```

### NPM Scripts
- `npm start`: Starts the Angular development server (`ng serve`) on port 4200.
- `npm run build`: Generates production build into `dist/truelabel-web/browser/`.
- `npm test`: Runs all unit tests with Vitest (`ng test --watch=false`).
- `npm run lint`: Lints all TypeScript, HTML, and CSS files with ESLint (`ng lint`).
- `npm run typecheck`: Performs strict TypeScript compiler verification without emitting (`tsc --noEmit -p tsconfig.app.json`).
- `npm run gen:api`: Generates TypeScript interfaces from backend OpenAPI spec (`openapi-typescript http://localhost:8080/v3/api-docs -o src/app/api/generated/schema.d.ts`). Requires the Spring Boot backend to be running.

### Runtime Configuration & Vercel Proxy
The frontend uses dynamic runtime configuration loaded before bootstrap via `provideAppInitializer`:
- A static `config.json` is served from the public web root (`public/config.json`).
- Exposed via `AppConfigService`.
- If the file cannot be loaded, it falls back to `http://localhost:8080`.
- In Docker, `docker-entrypoint.sh` writes `/usr/share/nginx/html/config.json` using the `API_BASE_URL` environment variable at container boot, avoiding rebuilding images for different environments.
- **Vercel `/api` proxy to Render (`frontend/vercel.json`):** In production, the Angular app is built with `apiBaseUrl: ""` and `features.urlScan: false`, and Vercel rewrites `/api/(.*)` to `https://truelabel-backend.onrender.com/api/$1`. Keeping API calls same-origin through Vercel is required because the backend issues the HttpOnly refresh token cookie with `SameSite=Strict` (`path=/api/v1/auth`); cross-origin browser requests directly to Render would not send that cookie.

### User Guide & Key Features

#### 1. Scan Page (`/scan`)
Accessible via top navigation with three primary modes using keyboard-accessible tabs:
- **Barcode Scanner:**
  - Real-time video scanning with rear camera selection using `@zxing/browser` and native `BarcodeDetector` when available.
  - Manual GTIN entry fallback with client-side checksum validation (GTIN-8, GTIN-12, GTIN-13, GTIN-14).
  - Unrecognized barcodes return `BARCODE_NOT_FOUND` and offer a seamless one-click photo capture prompt to ingest the packaging label directly to `POST /products/barcode/{code}/label-image`.
- **Packaging Label Photo Upload:**
  - Drag-and-drop zone or file picker supporting JPEG, PNG, and WebP (up to 10MB).
  - Client-side image preview with instant validation before upload to `POST /products/upload-image`.
- **Product Web Page URL:**
  - Ingest e-commerce product links (e.g., grocery store product pages) with client-side URL validation and SSRF-safe backend processing via `POST /products/url`.

#### 2. Product Detail Page (`/products/:id`)
- **Health Gauge:** Radial animated gauge displaying the deterministic 0–100 nutrition score with color thresholds (Excellent, Good, Moderate, Poor).
- **NOVA Classification:** Prominently highlights NOVA Group 1 to 4 ultra-processed food classification.
- **Data Completeness Banner:** Displays missing nutritional fields and offers an interactive modal dialog for consumers to supply missing label information.
- **Nutritional Facts Table:** Per-100g and per-serving breakdown of energy, macronutrients, sugars, fiber, and sodium.
- **Safety & Ingredient Insights:** Additive toxicity ratings, 50+ disguised hidden sugars, allergens, and cross-contamination declarations.
- **On-Demand AI Health Report:** Generates a Gemini-based evaluation grounded in label facts and hybrid RAG context; automatically cached in PostgreSQL.
- **Healthier Alternatives:** Displays catalog products within the same category having at least a +5 point higher nutrition score, detailing precise nutritional advantages.
- **Admin Management:** In-place edit modal for admins (`PATCH /products/{id}`) and delete action (`DELETE /products/{id}`).

#### 3. Scan History (`/history`)
- **Paginated History:** Chronological log of scans (`GET /users/me/scans`) with infinite scroll and manual "Load more" button.
- **Optimistic Removal:** Single-item deletion (`DELETE /users/me/scans/{scanId}`) with immediate optimistic UI update and automatic rollback on network failure.
- **Clear History:** Purges scan history (`DELETE /users/me/scans`) protected by an accessible confirmation dialog.
- **Comparison Selection Bar:** Checkboxes allowing users to pick 2 to 4 distinct products (deduplicated by product ID) with a sticky action bar to launch side-by-side comparison.

#### 4. Product Comparison (`/compare?ids=1,2,3`)
- **URL-Driven State:** Query parameters (`?ids=...`) serve as single source of truth for sharable comparison links.
- **Side-by-Side Nutrition Matrix:** Compares nutrients per 100g with automatic winner highlighting (`🏆 Best`), properly ignoring nulls and recognizing ties.
- **Interactive Picker:** Add products to comparison using a 300ms debounced catalog search or quick-pick from recent scans.
- **Collapsible Factor Breakdown:** Inspect individual scoring penalties and bonuses contributing to nutrition score differentials.
- **Mobile Responsive:** Horizontally scrollable comparison table with sticky first column for property names.

#### 5. Profile & Dietary Preferences (`/profile`)
- **Custom Dietary Filters:** Configure 14 major EU allergens to avoid, diet preferences (None, Vegetarian, Vegan), and medical conditions (Diabetes, Hypertension, High Cholesterol).
- **Nutrient Thresholds:** Set personal ceiling limits (e.g., maximum sugar or sodium).
- **Unsaved Changes Guard:** Functional `pendingChangesGuard` prevents accidental navigation loss with browser beforeunload confirmation.
- **Medical Disclaimer:** Clear guidance that insights are informational and do not replace certified medical advice.

### Dark Mode & Accessibility

- **Theme Toggle:** Switch between Light, Dark, and System theme from the header. Preferences persist in `localStorage` and automatically update when your operating system theme changes.
- **Focus Management:** `AppTitleStrategy` updates document title and shifts screen reader focus to the main `<h1>` on every route change.
- **Reduced Motion:** Respects user's `prefers-reduced-motion` settings across animations, transitions, and spinners.
- **Accessible Modals:** Built with `@angular/cdk/a11y` focus traps, ARIA attributes, and Escape key dismissal.
- **Offline Banner:** Automatically displays an alert bar when network connectivity is lost (`navigator.onLine`).

### Camera Permissions & Browser Requirements

- **Secure Context Required:** Web camera access for live barcode scanning requires HTTPS or `http://localhost`. Scanning over unencrypted LAN IP addresses will be disabled by the browser.
- **Rear Camera Selection:** Automatically requests `{ video: { facingMode: { ideal: 'environment' } } }` for mobile rear cameras.
- **Camera Fallback:** If camera access is denied or unavailable, use the manual GTIN input or upload a label photo.

### Troubleshooting

- **CORS Errors during local development:**
  Ensure the Spring Boot backend has `CORS` enabled for `http://localhost:4200` (enabled by default in `SecurityConfig`). Verify `public/config.json` points to the correct backend port (default: `http://localhost:8080`).
- **Camera Black Screen / Permission Denied:**
  Check browser site settings to ensure camera permissions are allowed. Make sure another application (e.g. video conferencing) is not currently locking the webcam.
- **Syncing Generated Types (`gen:api`):**
  When backend DTOs or endpoints change, start the Spring Boot backend (`./mvnw spring-boot:run`) and execute `npm run gen:api` in `/frontend`. Commit the updated `src/app/api/generated/schema.d.ts`.

### Docker Usage
Build and run the entire application stack including PostgreSQL, the Spring Boot API, and the Angular frontend:
```bash
# Start all services (db on 5432, backend on 8080, frontend on 4200)
docker compose up -d

# Build or run frontend service only
docker compose up -d --build frontend
```

---

## Privacy & Data Management

TrueLabel AI includes self-service data export and account deletion features intended to support good data-handling practices. **This project does not claim GDPR, CCPA, or other legal compliance**, and [docs/privacy-notes.md](docs/privacy-notes.md) is an engineering draft only—not legal advice or a compliance assessment.

- **What is Stored:**
  - **Account Credentials:** Email address, display name, user role, verification status, and a salted BCrypt password hash. Plaintext passwords are never stored or logged.
  - **Health & Dietary Profile:** Declared allergen sensitivities, dietary preferences (e.g. Vegan, Keto), medical conditions, and custom nutrient thresholds (sugar, sodium, saturated fat).
  - **Scan History:** Food products scanned by the user, timestamp of scan, and the input source (`BARCODE`, `IMAGE`, `URL`).
  - **Security Tokens:** Refresh tokens and single-use password reset tokens are stored exclusively as SHA-256 hashes.
- **Retention & Cleanup:**
  - Account and profile data are retained indefinitely while the account remains active.
  - Password reset tokens expire after 30 minutes; refresh tokens expire after 7 days.
  - A scheduled background task automatically purges expired or revoked tokens daily.
- **Data Export:**
  - Users can export a complete machine-readable JSON archive containing their account metadata, health profile, and full scan history at any time via `GET /api/v1/users/me/export` or the **"Download my data"** button in their Profile settings. Password hashes are strictly excluded from exports.
- **Account Deletion & Anonymization:**
  - Users can permanently delete their account via `DELETE /api/v1/users/me` (requires current password re-entry) or the **"Delete my account"** action in their Profile settings.
  - Deletion cascades automatically across the database (`ON DELETE CASCADE`), permanently deleting the user record, health profile, scan history, refresh tokens, and verification/reset tokens.
  - Product audit logs are preserved for catalog integrity but are strictly anonymized by setting `product_audit.user_id = NULL`.
  - All active user sessions, refresh tokens, and JWT validation caches are revoked immediately.

For draft technical notes and open items requiring legal review (not legal compliance), see [docs/privacy-notes.md](docs/privacy-notes.md).

---

## Known Limitations

- **Single-instance in-memory state:** Rate limiting (`CaffeineRateLimiter`), per-account failed login throttling (`AuthServiceImpl`), and the JWT token-version cache (`TokenVersionValidator`) are stored in-memory using Caffeine. They are not shared across multiple instances and reset on restart.
- **In-memory RAG index with local hash embeddings:** The RAG retriever builds an in-memory index at startup using `LocalHashEmbeddingProvider` by default (384-dim local hash vectors, not neural embeddings). There is no external vector database.
- **URL scanning disabled in production:** The Vercel production config (`frontend/vercel.json`) sets `features.urlScan: false`, so web-page URL ingestion is turned off in the deployed frontend.
- **Email delivery off by default:** `MAIL_ENABLED` defaults to `false`; password reset and email verification links are logged via `LoggingMailSender` instead of sent via SMTP unless explicitly configured.
- **No admin UI:** `ADMIN` endpoints (`PATCH`/`DELETE` on products) exist on the API and product detail modal actions exist, but there is no dedicated admin dashboard or user-management UI.
- **Render free-tier cold starts and DB limits:** The free-tier deployment in `render.yaml` experiences cold starts after inactivity and free PostgreSQL storage/lifetime limits.
- **No browser E2E tests:** Automated tests cover backend JUnit/Testcontainers suites and frontend Vitest specs, but there are no Playwright/Cypress end-to-end browser tests.
- **No demo-less public view:** Browsing product results, history, and comparisons requires authentication; without `DEMO_MODE=true` enabled, visitors must register an account first.

### Future Improvements

- **Redis-backed distributed state:** Replace the in-memory Caffeine `RateLimiter` implementation, per-account login throttling cache, and JWT token-version cache with Redis-backed stores to support multi-instance horizontal scaling.
