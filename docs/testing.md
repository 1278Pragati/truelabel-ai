# TrueLabel AI – Testing and Regression Guide

This document explains the testing strategy, regression test suite, and instructions on how to maintain and extend golden test fixtures in TrueLabel AI.

---

## 1. Test Architecture Overview

TrueLabel AI maintains three layers of test verification:

1. **Unit & Integration Tests**: Standard JUnit 5 (`*Test.java`) and Testcontainers PostgreSQL integration tests (`*IT.java`).
2. **Regression Test Suite**: Comprehensive regression tests under `src/test/java/com/truelabelai/truelabel_ai/regression/*RegressionTest.java` that lock in security boundaries, safety scoring, authorization, error sanitization, and rate-limiting contracts.
3. **Frontend Specs**: Vitest / Angular testing specs (`*.spec.ts`) verifying state management, auth interceptors, route guards, accessibility, and visual safety guarantees.

---

## 2. Running Tests

### Backend Tests

Tests fall into four groups based on external dependencies:

| Group | Command | External Requirements |
|---|---|---|
| **Pure unit, slice & regression tests** | See exclude command below | None (offline, no Docker, no Postgres) |
| **Spring Boot integration tests** (`*IntegrationTest`, `ActuatorAndOpenApiTest`, `AdminBootstrapTest`, `PublicSurfaceSecurityTest`, `TruelabelAiApplicationTests`) | `./mvnw test -Djacoco.skip=true` | Running PostgreSQL (`DB_URL`, defaults to `localhost:5432/truelabel_db`) |
| **End-to-end Testcontainers tests** (`*IT.java` extending `BaseIT`) | `./mvnw verify` | Docker daemon (uses Testcontainers PostgreSQL; CI also provides a fallback Postgres service) |
| **Live network tests** (`@Tag("network")`) | `./mvnw test -Dgroups=network -Djacoco.skip=true` | Internet / DNS access (excluded from default builds) |

```bash
# Run unit, slice, and regression tests only (no Docker or Postgres required)
./mvnw test -Djacoco.skip=true \
  -Dtest='!*IT,!*IntegrationTest,!ActuatorAndOpenApiTest,!AdminBootstrapTest,!PublicSurfaceSecurityTest,!TruelabelAiApplicationTests'

# Run the dedicated regression suite (no Docker or Postgres required)
./mvnw test -Dtest="*RegressionTest" -Djacoco.skip=true

# Run a specific regression test class
./mvnw test -Dtest=SafetyMatrixRegressionTest -Djacoco.skip=true
./mvnw test -Dtest=AuthorizationRegressionTest -Djacoco.skip=true
./mvnw test -Dtest=InputAbuseRegressionTest -Djacoco.skip=true
./mvnw test -Dtest=ErrorContractRegressionTest -Djacoco.skip=true
./mvnw test -Dtest=RateLimitingRegressionTest -Djacoco.skip=true

# Run full unit + Spring Boot integration suite (requires PostgreSQL)
./mvnw test -Djacoco.skip=true

# Run full Maven verify lifecycle (unit + integration + Testcontainers *IT + JaCoCo; requires Docker and PostgreSQL)
./mvnw verify

# Run opt-in live network / DNS tests (excluded by default)
./mvnw test -Dgroups=network -Djacoco.skip=true
```

#### Tests Requiring PostgreSQL (Surefire)
- `ActuatorAndOpenApiTest`
- `AdminBootstrapTest`
- `AuthIntegrationTest`
- `PublicSurfaceSecurityTest`
- `TruelabelAiApplicationTests`
- `controller/AlternativesIntegrationTest`
- `controller/BarcodeLabelImageIntegrationTest`
- `controller/PersonalizedInsightsIntegrationTest`
- `controller/ProductCatalogIntegrationTest`
- `controller/ProductComparisonIntegrationTest`
- `controller/ProductUrlIntegrationTest`
- `controller/UserScanIntegrationTest`
- `ratelimit/RateLimitingAndCorsIntegrationTest`

#### Tests Requiring Docker / Testcontainers (Failsafe)
- `AiReportLifecycleE2EIT`
- `FlywayMigrationIT`
- `PersonalizedInsightsE2EIT`
- `ProductComparisonAndAlternativesE2EIT`
- `ProductLifecycleE2EIT`
- `ProductUrlIngestionE2EIT`
- `RateLimiterE2EIT`
- `TestcontainersServiceConnectionIT`

> [!NOTE]
> `WebPageFetchServiceTest` and `UrlSafetyValidatorTest` are hermetic and pass offline with mocked HTTP clients and DNS resolvers. Only `@Tag("network")` tests perform live DNS resolution.

### Frontend Tests
```bash
# Run all frontend tests once (headless)
npm --prefix frontend test -- --watch=false

# Run frontend tests with watch mode during development
npm --prefix frontend test

# Run frontend linter and typecheck
npm --prefix frontend run lint
npm --prefix frontend run typecheck
```

---

## 3. Security & Safety Regression Suite

The regression suite is designed to prevent regressions across core safety and security invariants:

| Test Class | Focus & Guarantees |
|------------|-------------------|
| `SafetyMatrixRegressionTest` | Parameterized matrix test across 9 user profile archetypes $\times$ 11 golden product fixtures (99 evaluations) asserting verdict (`SAFE`, `CAUTION`, `UNSAFE`, `DATA_GAP`), reasons, and confidence. |
| `AuthorizationRegressionTest` | Verifies all protected `/api/v1` routes return 401 without Bearer JWT, admin-only endpoints (`PATCH`/`DELETE` on products) return 403 for `ROLE_USER`, and user data isolation across all `UserController` endpoints. |
| `InputAbuseRegressionTest` | Rejects file uploads $>10$MB with HTTP 413, disguised files (PDF magic bytes `%PDF` with `.jpg`) with HTTP 400, SSRF payload list with HTTP 400, escapes SQL LIKE wildcards (`%`, `_`), and rejects sort injection with HTTP 400. |
| `ErrorContractRegressionTest` | Verifies every error response adheres to `{timestamp, status, error, message, path}` and never leaks stack traces (`at com.truelabelai`), raw upstream error bodies, or JWT/password tokens. |
| `RateLimitingRegressionTest` | Verifies token bucket exhaustion on EXPENSIVE (10/min and 100/day) and AUTH (10/min) tiers, 5-attempt per-account login lockout, and checks that forged `X-Forwarded-For` headers cannot bypass limits. |

---

## 4. Safety Matrix and Golden Fixtures

### Golden Directory Structure
Golden fixtures are located in:
```text
src/test/resources/golden/
└── products/
    ├── basis_unknown.json           # Missing / ambiguous serving size basis
    ├── cocoa_butter_chocolate.json   # Chocolate with cocoa butter (dairy-free)
    ├── full_data_safe.json          # Complete nutritional data, clean ingredients
    ├── full_data_unsafe.json        # Extreme high sugar and high sodium
    ├── indian_label_ins.json        # Indian label declaring INS additive codes
    ├── no_ingredients.json          # Missing ingredient list
    ├── no_sodium.json               # Composition missing sodium/salt
    ├── no_sugar.json                # Composition missing carbohydrates/sugars
    ├── peanut_butter.json           # Peanut-rich product
    ├── plant_milk_product.json      # Fortified almond/plant milk
    └── sugar_first_biscuit.json     # Refined sugar as first ingredient
```

### User Profiles Evaluated
The matrix tests each product against 9 profile configurations:
1. `NO_PROFILE`: Anonymous / healthy baseline.
2. `PEANUT_ALLERGY`: Declared peanut allergen category.
3. `MILK_ALLERGY`: Declared dairy / milk allergen category.
4. `GLUTEN_ALLERGY`: Declared gluten / wheat allergen category.
5. `VEGAN`: Vegan dietary preference (rejects dairy, eggs, gelatin, meat, honey).
6. `VEGETARIAN`: Vegetarian dietary preference (rejects meat, animal rennet).
7. `DIABETES`: Diabetic condition (strict thresholds on added sugars and carbs).
8. `HYPERTENSION`: Hypertensive condition (strict thresholds on sodium).
9. `HIGH_CHOLESTEROL`: High cholesterol condition (strict thresholds on saturated fats).

---

## 5. How to Extend Golden Files

When adding support for a new food category, regional labeling standard (e.g. EU Nutri-Score, FDA nutrition facts), or new allergen/additive rules, follow these steps:

### Step 1: Create the Golden JSON Fixture
Add a new JSON file under `src/test/resources/golden/products/<fixture_name>.json`. Follow the JSON representation of `Product` and `Composition`:
```json
{
  "productName": "Example Fortified Oat Milk",
  "brand": "OatLife",
  "servingSize": "250ml",
  "ingredients": [
    {
      "name": "Oat Base (Water, Oats)",
      "orderIndex": 1,
      "percentage": 90.0,
      "subIngredients": []
    },
    {
      "name": "Sunflower Oil",
      "orderIndex": 2,
      "percentage": null,
      "subIngredients": []
    }
  ],
  "composition": {
    "servingSize": "250ml",
    "energyKcal": 45.0,
    "proteins": 1.0,
    "carbohydrates": 6.5,
    "sugars": 2.5,
    "fat": 1.5,
    "saturatedFat": 0.2,
    "fiber": 0.8,
    "sodium": 40.0,
    "salt": 0.1,
    "additionalNutrients": {
      "basis": "per 100ml"
    }
  }
}
```

> [!NOTE]
> Do not add a top-level `"basis"` property to `composition` directly in the JSON; basis is normalized via `additionalNutrients["basis"]` or parsed from `servingSize`.

### Step 2: Register in `SafetyMatrixRegressionTest`
1. Add the fixture constant in `SafetyMatrixRegressionTest.java`:
   ```java
   private static final String FIXTURE_NEW_ITEM = "new_item.json";
   ```
2. Add the fixture to `productFixtures()` stream so it is evaluated across all user profiles.
3. Define the expected verdict logic in `assertVerdictForCombination(...)` for each of the 9 profiles.

### Step 3: Run the Matrix Test
```bash
./mvnw test -Dtest=SafetyMatrixRegressionTest -Djacoco.skip=true
```
Ensure all 9 combinations pass without regressions in the existing fixtures.

---

## 6. Continuous Integration (CI) Enforcement

In `.github/workflows/ci.yml`, the dedicated regression step runs as:
```yaml
- name: Security & Safety Regression Suite
  run: ./mvnw --batch-mode test -Dtest="*RegressionTest"
```
If any security invariant, authorization check, or safety scoring threshold fails, the build will immediately fail and block PR merge.
