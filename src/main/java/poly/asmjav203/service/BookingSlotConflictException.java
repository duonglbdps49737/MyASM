package poly.asmjav203.service;

import java.time.LocalDate;
import java.util.List;
import lombok.Getter;

/** Structured domain exception for consultant time-slot conflicts and past time slots. */
@Getter
public class BookingSlotConflictException extends RuntimeException {
    public static final String CODE_OCCUPIED = "booking.time.occupied";
    public static final String CODE_PAST = "booking.time.past";
    public static final String CODE_DUPLICATE_IN_CART = "booking.time.duplicateInCart";

    private final List<SlotViolation> violations;

    public BookingSlotConflictException(List<SlotViolation> violations) {
        super(violations == null || violations.isEmpty()
                ? "Consultation time slot is unavailable."
                : violations.get(0).getMessageCode());
        this.violations = violations == null ? List.of() : List.copyOf(violations);
    }

    public static BookingSlotConflictException occupied(
            Integer itemIndex, Integer consultantId, LocalDate preferredDate, String preferredTime) {
        return new BookingSlotConflictException(
                List.of(new SlotViolation(itemIndex, consultantId, preferredDate, preferredTime, CODE_OCCUPIED)));
    }

    public static BookingSlotConflictException past(
            Integer itemIndex, Integer consultantId, LocalDate preferredDate, String preferredTime) {
        return new BookingSlotConflictException(
                List.of(new SlotViolation(itemIndex, consultantId, preferredDate, preferredTime, CODE_PAST)));
    }

    public static BookingSlotConflictException duplicateInCart(
            Integer itemIndex, Integer consultantId, LocalDate preferredDate, String preferredTime) {
        return new BookingSlotConflictException(
                List.of(new SlotViolation(
                        itemIndex, consultantId, preferredDate, preferredTime, CODE_DUPLICATE_IN_CART)));
    }

    @Getter
    public static final class SlotViolation {
        private final Integer itemIndex;
        private final Integer consultantId;
        private final LocalDate preferredDate;
        private final String preferredTime;
        private final String messageCode;

        public SlotViolation(
                Integer itemIndex,
                Integer consultantId,
                LocalDate preferredDate,
                String preferredTime,
                String messageCode) {
            this.itemIndex = itemIndex;
            this.consultantId = consultantId;
            this.preferredDate = preferredDate;
            this.preferredTime = preferredTime;
            this.messageCode = messageCode;
        }
    }
}
