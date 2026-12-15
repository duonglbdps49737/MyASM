package poly.asmjav203.model;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.Getter;

/** Standard fixed consultation time slots and Vietnam business-timezone past-slot checks. */
@Getter
public enum ConsultationTimeSlot {
    MORNING("09:00–11:00", LocalTime.of(9, 0), LocalTime.of(11, 0)),
    EARLY_AFTERNOON("13:00–15:00", LocalTime.of(13, 0), LocalTime.of(15, 0)),
    LATE_AFTERNOON("15:00–17:00", LocalTime.of(15, 0), LocalTime.of(17, 0));

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private static final Map<String, ConsultationTimeSlot> BY_LABEL;
    private static final Set<String> LABELS;

    static {
        Map<String, ConsultationTimeSlot> map = new LinkedHashMap<>();
        for (ConsultationTimeSlot slot : values()) {
            map.put(slot.label, slot);
        }
        BY_LABEL = Collections.unmodifiableMap(map);
        LABELS = Collections.unmodifiableSet(new LinkedHashSet<>(map.keySet()));
    }

    private final String label;
    private final LocalTime startTime;
    private final LocalTime endTime;

    ConsultationTimeSlot(String label, LocalTime startTime, LocalTime endTime) {
        this.label = label;
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public static Optional<ConsultationTimeSlot> fromLabel(String label) {
        if (label == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(BY_LABEL.get(label));
    }

    public static Set<String> labels() {
        return LABELS;
    }

    public boolean isPast(LocalDate date, Clock clock) {
        Objects.requireNonNull(clock, "clock must not be null");
        if (date == null) {
            return false;
        }
        LocalDate today = LocalDate.now(clock);
        if (date.isBefore(today)) {
            return true;
        }
        if (date.isAfter(today)) {
            return false;
        }
        return !LocalTime.now(clock).isBefore(startTime);
    }

    public static boolean isPastLabel(LocalDate date, String preferredTime, Clock clock) {
        return fromLabel(preferredTime).map(slot -> slot.isPast(date, clock)).orElse(false);
    }

    public static Set<String> pastLabelsFor(LocalDate date, Clock clock) {
        return Arrays.stream(values())
                .filter(slot -> slot.isPast(date, clock))
                .map(ConsultationTimeSlot::getLabel)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
    }
}
