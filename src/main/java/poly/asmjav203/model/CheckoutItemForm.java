package poly.asmjav203.model;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CheckoutItemForm extends BookingScheduleForm {
    @NotNull(message = "{booking.checkout.itemInvalid}")
    @Positive(message = "{booking.checkout.itemInvalid}")
    private Long cartItemId;
}
