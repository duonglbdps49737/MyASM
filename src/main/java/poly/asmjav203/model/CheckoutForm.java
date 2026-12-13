package poly.asmjav203.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CheckoutForm {
    @NotBlank(message = "{booking.name.required}")
    @Size(max = 100, message = "{booking.name.max}")
    private String fullName;

    @NotEmpty(message = "{booking.checkout.itemsRequired}")
    @Valid
    private List<CheckoutItemForm> items = new ArrayList<>();

    public void setItems(List<CheckoutItemForm> items) {
        this.items = items == null ? new ArrayList<>() : new ArrayList<>(items);
    }
}
