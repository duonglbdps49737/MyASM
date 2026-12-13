package poly.asmjav203.model;

import jakarta.validation.constraints.FutureOrPresent;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.Set;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Shared consultation schedule fields (date, allowed time slot, note) for single booking and cart checkout. */
@Getter
@Setter
@NoArgsConstructor
public abstract class BookingScheduleForm {
    public static final String TIME_SLOT_PATTERN = "09:00–11:00|13:00–15:00|15:00–17:00";
    public static final Set<String> TIME_SLOTS = Set.of(TIME_SLOT_PATTERN.split("\\|"));

    @NotNull(message = "{booking.date.required}")
    @FutureOrPresent(message = "{booking.date.future}")
    private LocalDate preferredDate;

    @NotBlank(message = "{booking.time.required}")
    @Pattern(regexp = TIME_SLOT_PATTERN, message = "{booking.time.required}")
    private String preferredTime;

    @Size(max = 255, message = "{booking.note.max}")
    private String note;
}
