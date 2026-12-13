package poly.asmjav203.model;

import java.util.List;
import poly.asmjav203.support.Texts;

/** Status scope filter for Admin analytics reports. */
public enum ReportStatusScope {
    ACTIVE(List.of(BookingStatus.PENDING.name(), BookingStatus.CONFIRMED.name())),
    CONFIRMED(List.of(BookingStatus.CONFIRMED.name())),
    PENDING(List.of(BookingStatus.PENDING.name())),
    REJECTED(List.of(BookingStatus.REJECTED.name())),
    ALL(List.of(BookingStatus.PENDING.name(), BookingStatus.CONFIRMED.name(), BookingStatus.REJECTED.name()));

    private final List<String> statusCodes;

    ReportStatusScope(List<String> statusCodes) {
        this.statusCodes = statusCodes;
    }

    public List<String> getStatusCodes() {
        return statusCodes;
    }

    public static ReportStatusScope parse(String raw) {
        String normalized = Texts.upper(raw);
        if (normalized.isEmpty()) {
            return ACTIVE;
        }
        for (ReportStatusScope scope : values()) {
            if (scope.name().equals(normalized)) {
                return scope;
            }
        }
        return ACTIVE;
    }
}
