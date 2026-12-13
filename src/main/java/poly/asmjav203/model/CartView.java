package poly.asmjav203.model;

import java.math.BigDecimal;
import java.util.List;
import lombok.Getter;

@Getter
public class CartView {
    private final Long cartId;
    private final List<CartItem> items;
    private final BigDecimal total;

    public CartView(Long cartId, List<CartItem> items, BigDecimal total) {
        this.cartId = cartId;
        this.items = items == null ? List.of() : List.copyOf(items);
        this.total = total == null ? BigDecimal.ZERO : total;
    }

    public int getItemCount() {
        return items.size();
    }

    public boolean canCheckout() {
        return !items.isEmpty() && items.stream().allMatch(CartItem::isActive);
    }
}
