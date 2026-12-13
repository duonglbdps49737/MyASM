package poly.asmjav203.controller;

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.service.ShoppingCartService;

@Controller
public class CartController {
    private final ShoppingCartService cartService;

    public CartController(ShoppingCartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping("/cart")
    public String view(Model model, Principal principal) {
        model.addAttribute("cart", cartService.findCart(principal.getName()));
        return "cart/list";
    }

    @PostMapping("/cart/items")
    public String add(
            @RequestParam int packageId,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        ShoppingCartService.AddResult result = cartService.addPackage(packageId, principal.getName());
        redirectAttributes.addFlashAttribute(switch (result) {
            case ADDED -> "cartItemAdded";
            case ALREADY_PRESENT -> "cartItemDuplicate";
            case UNAVAILABLE -> "cartPackageUnavailable";
        }, true);
        return "redirect:/cart";
    }

    @PostMapping("/cart/items/{itemId}/remove")
    public String remove(
            @PathVariable long itemId,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        redirectAttributes.addFlashAttribute(
                cartService.removeItem(itemId, principal.getName()) ? "cartItemRemoved" : "cartItemMissing",
                true);
        return "redirect:/cart";
    }
}
