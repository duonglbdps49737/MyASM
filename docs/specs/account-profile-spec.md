# Spec: Account Profile & Change Password (`ACCOUNT-01`)

## Objective
Allow every signed-in user (`STUDENT`, `CONSULTANT`, `ADMIN`) to view/update their own profile (`/account/profile`) and change their password (`/account/change-password`), completing `ACCOUNT-01` in `Assignment.pdf` (p. 26).

## Functional Requirements
1. **View & Update Profile (`GET/POST /account/profile`)**:
   - Requires authentication (`anyRequest().authenticated()`); anonymous users redirect to `/login`.
   - Displays read-only email, account creation date, and assigned roles (`STUDENT` / `CONSULTANT` / `ADMIN`).
   - Allows updating `fullName` (`@NotBlank`, max 100 chars, trimmed before persistence).
   - Scoped strictly to `Principal.getName()` (no `accountId` parameter accepted from client).
2. **Change Password (`GET/POST /account/change-password`)**:
   - Requires authentication; CSRF protected.
   - Reuses `PasswordForm` (`password`, `confirmPassword`, 8–72 chars, ≤ 72 UTF-8 bytes, must match) plus `currentPassword` (`@NotBlank`).
   - Verifies `currentPassword` against stored BCrypt hash; rejects mismatched current password or a new password identical to the current password.
   - Never renders or echoes any password value in HTML.
   - Encodes new password with BCrypt (cost 12), invalidating stale Remember-Me cookies automatically, and sends a bilingual `PASSWORD_CHANGED` in-app notification.

## Boundaries
- **Always:** Enforce CSRF, server-side validation, CSP (no inline `<script>` or `style=`), and 100% VI/EN message key parity.
- **Ask first:** Schema changes or new dependencies (none needed; `V006` already grants `UPDATE ON dbo.accounts`).
- **Never:** Trust client-supplied account IDs or display password hashes/plaintext.

## Verification
- Unit tests in `AccountServiceTest` (profile fetch/update, change password outcomes).
- WebMvc + Security tests in `AccountProfileControllerTest` (auth redirect, CSRF 403, profile update, validation errors, wrong current password, same password, successful change).
- Full suite + JaCoCo coverage (`./mvnw -o -B test -Pcoverage jacoco:report`).
