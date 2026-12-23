# TrueLabel AI — Privacy Notes & Compliance Architecture

> [!WARNING]
> **DRAFT — NEEDS LEGAL REVIEW**  
> This document describes the technical architecture and personal data handling mechanisms implemented in TrueLabel AI. It is intended for software engineers, product managers, and legal counsel. It does not constitute formal legal advice and must be reviewed and approved by qualified legal counsel prior to commercial deployment.

---

## 1. Overview & Data Minimization Principles

TrueLabel AI is designed according to **privacy-by-design** and **data minimization** principles under the European Union General Data Protection Regulation (GDPR), California Consumer Privacy Act (CCPA/CPRA), and related global privacy frameworks.

Personal data is collected only to the extent necessary to deliver transparency insights on food product packaging labels, dietary compatibility checks, and health assessments.

---

## 2. Categories of Personal Data Collected

| Category | Specific Data Elements | Purpose & Processing Legal Basis |
| :--- | :--- | :--- |
| **Account Identity** | Email address, display name, account role | Account authentication, token generation, service delivery (GDPR Art. 6(1)(b) Contract Performance). |
| **Authentication Credentials** | Salted BCrypt password hash (cost factor 10), token version integer, refresh token SHA-256 hash | Identity verification, session rotation, account security. Plaintext passwords are never stored or logged. |
| **Health & Dietary Profile** | Declared allergen sensitivities, dietary preferences (e.g. Vegan, Keto), medical conditions (e.g. Diabetes, Hypertension), custom nutrient thresholds | Personalized product safety verdicts and nutritional warnings (GDPR Art. 9(2)(a) Explicit User Consent). |
| **Product Scan History** | Scanned product IDs, scan timestamp, input source (`IMAGE`, `BARCODE`, `URL`) | User scan history dashboard, repeated comparison access (GDPR Art. 6(1)(b) Contract Performance). |
| **Network & Security Telemetry** | IP address (temporary in-memory Caffeine cache), user agent | Rate limiting (AUTH, EXPENSIVE, DEFAULT tiers) to prevent abuse and credential stuffing (GDPR Art. 6(1)(f) Legitimate Interests). Not persisted to permanent relational database tables. |
| **Audit Logs** | `product_audit` (`product_id`, `user_id`, `action`, `created_at`) | Catalog change tracking and integrity. Anonymized automatically upon account deletion. |

---

## 3. Data Subject Rights & Technical Mechanisms

### 3.1 Right of Access & Data Portability (GDPR Art. 15 & Art. 20)
- **Endpoint:** `GET /api/v1/users/me/export`
- **Frontend Action:** *Profile Settings → "Download my data"*
- **Format:** Machine-readable JSON export containing:
  - Account profile (`id`, `email`, `displayName`, `role`, `emailVerified`, timestamps).
  - Health & dietary profile (declared allergens, dietary preferences, health conditions, threshold rules).
  - Complete chronological scan history.
- **Security Control:** Password hashes and session secrets are strictly excluded from the export payload.

### 3.2 Right to Erasure ("Right to be Forgotten", GDPR Art. 17)
- **Endpoint:** `DELETE /api/v1/users/me`
- **Payload:** Requires re-entering current password in the request body (`DeleteAccountRequest`).
- **Frontend Action:** *Profile Settings → "Delete my account"* (triggers confirmation modal requiring password).
- **Execution & Cascade Deletion:**
  - Database foreign keys specify `ON DELETE CASCADE` across `user_profiles`, `user_scans`, `refresh_tokens`, `password_reset_tokens`, and `email_verification_tokens`.
  - Prior to deleting the `users` record, the system executes an update statement to anonymize `product_audit` records:
    ```sql
    UPDATE product_audit SET user_id = NULL WHERE user_id = :userId;
    ```
  - All active user sessions are invalidated by clearing the in-memory `TokenVersionValidator` cache and revoking all refresh tokens.

### 3.3 Right to Rectification (GDPR Art. 16)
- **Endpoint:** `PUT /api/v1/users/me/profile` (updates dietary preferences, allergens, and thresholds).
- **Endpoint:** `POST /api/v1/users/me/password` (updates credentials, invalidates token version, revokes refresh tokens).

---

## 4. Account Lifecycle & Security Architecture

### 4.1 Password Reset & Verification Tokens
- **Endpoint:** `POST /api/v1/auth/forgot-password`
  - Always returns `202 Accepted` regardless of whether the email exists in the database to prevent email enumeration attacks.
  - Generates a cryptographically strong UUID token stored exclusively as a SHA-256 hash in `password_reset_tokens`.
  - Reset tokens are strictly single-use and expire after 30 minutes.
- **Endpoint:** `POST /api/v1/auth/reset-password`
  - Validates token hash, checks expiration and single-use status, validates new password complexity policy, updates password hash, increments `token_version`, and revokes all active refresh tokens.
- **Endpoint:** `POST /auth/verify-email`
  - Validates one-time verification token and marks `users.email_verified = true`.

### 4.2 Token Version Invalidation & Replay Defense
- Every password reset, password change, role modification, or account disabling increments the `users.token_version` counter.
- Stateless access tokens contain a `tv` claim. The server validates that the JWT's `tv` matches the active user token version in database/Caffeine cache. Old tokens become invalid immediately upon security events.

### 4.3 Retention Schedule & Background Cleanup
- **Active User Data:** Retained until user deletes account or clears history.
- **Scan History:** Users can delete individual scans (`DELETE /api/v1/users/me/scans/{id}`) or clear all scans (`DELETE /api/v1/users/me/scans`) at will.
- **Expired/Revoked Tokens:** Automatically purged from database by daily `@Scheduled` cleanup cron jobs.

---

## 5. Subprocessors & Third-Party Sharing

| Subprocessor | Data Transmitted | Purpose | Safeguards |
| :--- | :--- | :--- | :--- |
| **Google Generative AI (Gemini Vision)** | Uploaded packaging label image / OCR text (no user identity attached) | Extraction of ingredients, nutrition table, and marketing claims | Ephemeral transmission via HTTPS API; zero user credentials or personal identifiers are passed to the model. |
| **Open Food Facts API** | Product Barcode (GTIN) | Barcode catalog lookups | Open public database query; user identity and IP are not forwarded. |
| **Transactional Email Provider (SMTP / SES / SendGrid)** | Recipient email, tokenized verification / password reset URL | Transactional email delivery | Implementations of `MailSender` must enforce TLS delivery and sign Data Processing Agreements (DPAs). |

---

## 6. Action Items for Legal Review

Prior to general public release:
1. [ ] Confirm appropriate legal basis for processing dietary/allergen health data (GDPR Article 9 explicit consent vs contractual necessity).
2. [ ] Review retention windows for anonymized audit records (`product_audit`).
3. [ ] Finalize Data Processing Agreements (DPAs) with any third-party SMTP and cloud hosting vendors.
4. [ ] Ensure Cookie Banner and Terms of Service links are presented on registration.
