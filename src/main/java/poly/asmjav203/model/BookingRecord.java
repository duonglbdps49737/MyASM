package poly.asmjav203.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.Getter;

@Getter
public class BookingRecord {
    private final Long id;
    private final String fullName;
    private final String email;
    private final List<BookingItemRecord> items;
    private final LocalDate createdDate;
    private final String status;
    private final boolean consultantApprovalRequired;

    public BookingRecord(
            Long id,
            String fullName,
            String email,
            String packageName,
            String consultantName,
            BigDecimal price,
            LocalDate preferredDate,
            String preferredTime,
            String note,
            LocalDate createdDate,
            String status) {
        this(
                id,
                fullName,
                email,
                List.of(new BookingItemRecord(
                        null,
                        packageName,
                        consultantName,
                        price,
                        null,
                        preferredDate,
                        preferredTime,
                        note)),
                createdDate,
                status);
    }

    public BookingRecord(
            Long id,
            String fullName,
            String email,
            List<BookingItemRecord> items,
            LocalDate createdDate,
            String status) {
        this(id, fullName, email, items, createdDate, status, false);
    }

    public BookingRecord(
            Long id,
            String fullName,
            String email,
            List<BookingItemRecord> items,
            LocalDate createdDate,
            String status,
            boolean consultantApprovalRequired) {
        this.id = id;
        this.fullName = fullName;
        this.email = email;
        this.items = items == null ? List.of() : List.copyOf(items);
        this.createdDate = createdDate;
        this.status = status;
        this.consultantApprovalRequired = consultantApprovalRequired;
    }

    public String getPackageName() {
        return items.isEmpty() ? "" : items.get(0).getPackageName();
    }

    public String getConsultantName() {
        return items.isEmpty() ? "" : items.get(0).getConsultantName();
    }

    public BigDecimal getPrice() {
        return items.isEmpty() ? BigDecimal.ZERO : items.get(0).getPrice();
    }

    public LocalDate getPreferredDate() {
        return items.isEmpty() ? null : items.get(0).getPreferredDate();
    }

    public String getPreferredTime() {
        return items.isEmpty() ? "" : items.get(0).getPreferredTime();
    }

    public String getNote() {
        return items.isEmpty() ? null : items.get(0).getNote();
    }
}
