# Spec: Admin Reports & Analytics (`REPORT-01` / `BR-REPORT-*`)

## Objective
Provide administrators with live, database-backed analytics and exportable reports under `/admin/reports` (with `/admin/report` redirecting to `/admin/reports`), completing `REPORT-01` in `Assignment.pdf` (pp. 27–28) and closing open decision `D-10`:

1. **Revenue by Consultation Category** (`GROUP BY` category):
   - Localized category name (VI/EN with VI fallback)
   - Total revenue (`SUM`)
   - Total booked items (`COUNT`)
   - Max price (`MAX`), Min price (`MIN`), Average price (`AVG`)
2. **Top 10 Customers by Booking Volume** (`GROUP BY` account, `Pageable.ofSize(10)`):
   - Account email / username & full name
   - Total distinct bookings (`COUNT(DISTINCT b.id)`)
   - Total spend (`SUM`)
   - First booking date (`MIN`) & latest booking date (`MAX`)
3. **Top Consultants by Sessions & Revenue** (`GROUP BY` consultant):
   - Consultant code, full name, localized specialty (VI/EN with VI fallback)
   - Total consultation items (`COUNT`)
   - Total related revenue (`SUM`)
4. **Interactive Filters & Safe CSV Export**:
   - Filter by booking status scope: `ACTIVE` (default: `PENDING` + `CONFIRMED`, excluding `REJECTED`), `CONFIRMED`, `PENDING`, `REJECTED`, or `ALL`.
   - Filter by optional date range (`from` / `to` on `booking.createdAt`); if `from > to`, swap safely so queries never fail.
   - Export any of the 3 report sections to UTF-8 CSV (with BOM for Excel Vietnamese compatibility) via `GET /admin/reports/export?section=category|customers|consultants&status=...&from=...&to=...`, neutralizing CSV formula injection (`=`, `+`, `-`, `@`, `\t`, `\r`).

## Tech Stack
- Java 17 target, Spring Boot 4.2.0, Spring Data JPA (JPQL `GROUP BY` + Projection interfaces), Thymeleaf, Lombok (`@Value`), Bootstrap 5.3.9.
- Zero new Maven dependencies; zero DB DDL changes (reads existing `bookings`, `booking_items`, `consultation_packages`, `consultation_categories`, `consultants`, `accounts`).

## Commands
- Focused tests (TDD loop): `./mvnw -o test -Dtest=JpaRepositoriesTest,AdminReportServiceTest,AdminReportControllerTest`
- Full suite + JaCoCo coverage: `./mvnw -B test -Pcoverage jacoco:report`
- VI/EN message parity: `diff -u <(grep -E '^[a-zA-Z0-9_.-]+=' src/main/resources/messages.properties | cut -d= -f1 | sort) <(grep -E '^[a-zA-Z0-9_.-]+=' src/main/resources/messages_en.properties | cut -d= -f1 | sort)`

## Project Structure
- `src/main/java/poly/asmjav203/repository/BookingItemRepository.java` — JPQL `GROUP BY` + `COUNT/SUM/AVG/MAX/MIN` projections
- `src/main/java/poly/asmjav203/model/` — `@Value` report DTOs (`CategoryRevenueReport`, `TopCustomerReport`, `ConsultantPerformanceReport`, `AdminReportOverview`, `ReportStatusScope`)
- `src/main/java/poly/asmjav203/service/AdminReportService.java` — aggregation, localized naming, KPI overview, safe CSV export
- `src/main/java/poly/asmjav203/controller/AdminReportController.java` — `/admin/reports`, `/admin/report`, `/admin/reports/export`
- `src/main/resources/templates/admin/reports/index.html` — CSP-compliant bilingual report dashboard using semantic `<progress>` bars
- `src/test/java/poly/asmjav203/` — `JpaRepositoriesTest`, `AdminReportServiceTest`, `AdminReportControllerTest`

## Code Style
- Constructor injection, `@Transactional(readOnly = true)` on JPA reads (`open-in-view=false`), Lombok `@Value` on immutable DTOs, `Roles.ADMIN` for authorization.
- Strict CSP compliance in Thymeleaf templates: zero inline `<script>` or `style=` attributes.

## Testing Strategy (TDD)
- **Slice 1 (JPA `@DataJpaTest`):** Verify `GROUP BY` + `SUM/COUNT/MAX/MIN/AVG`, status filter, date range filter, Top 10 limit, and empty-database handling on H2 SQL Server compatibility mode.
- **Slice 2 (Unit `AdminReportServiceTest`):** Verify KPI totals, VI/EN localization fallback, inverted date range normalization, and CSV UTF-8 BOM + formula-injection neutralization.
- **Slice 3 (WebMvc `AdminReportControllerTest`):** Verify security matrix (Anonymous → `/login`, `STUDENT`/`CONSULTANT` → `403`, `ADMIN` → `200`), `/admin/report` redirect, CSV headers/content, and invalid export section → `400`.

## Boundaries
- **Always:** Run tests before every commit; maintain 100% VI/EN message key parity; enforce strict CSP and CSV formula safety.
- **Ask first:** Any schema DDL changes or new external dependencies.
- **Never:** Expose reports to non-`ADMIN` roles; hardcode credentials; skip failing tests.

## Success Criteria
- All 3 `REPORT-01` tables render accurate database aggregates (`GROUP BY`, `COUNT`, `SUM`, `AVG`, `MAX`, `MIN`, Top 10 cap) in VI and EN.
- CSV export downloads valid UTF-8 BOM CSV with formula-injection protection.
- Full test suite + JaCoCo passes and GitHub Actions CI turns green.
