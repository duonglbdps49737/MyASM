package poly.asmjav203.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class BookingForm extends BookingScheduleForm {
    @NotNull(message = "{booking.package.required}")
    @Positive(message = "{booking.package.required}")
    private Integer packageId;

    @NotNull(message = "{booking.consultant.required}")
    @Positive(message = "{booking.consultant.required}")
    private Integer consultantId;

    @NotBlank(message = "{booking.name.required}")
    @Size(max = 100, message = "{booking.name.max}")
    private String fullName;

    private String email;
}
