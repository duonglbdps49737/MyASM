package poly.asmjav203.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.model.BookingForm;
import poly.asmjav203.model.BookingRecord;
import poly.asmjav203.model.CartItem;
import poly.asmjav203.model.CartView;
import poly.asmjav203.model.CheckoutForm;
import poly.asmjav203.model.CheckoutItemForm;
import poly.asmjav203.model.Consultant;
import poly.asmjav203.model.ConsultationPackage;
import poly.asmjav203.model.OccupiedSlotsResponse;
import poly.asmjav203.service.ConsultationCatalogService;
import poly.asmjav203.service.BookingService;
import poly.asmjav203.service.BookingSlotConflictException;
import poly.asmjav203.service.ShoppingCartService;

@Controller
public class BookingController {
    private final ConsultationCatalogService catalogService;
    private final BookingService bookingService;
    private final ShoppingCartService cartService;

    public BookingController(
            ConsultationCatalogService catalogService,
            BookingService bookingService,
            ShoppingCartService cartService) {
        this.catalogService = catalogService;
        this.bookingService = bookingService;
        this.cartService = cartService;
    }

    @GetMapping(value = "/booking/occupied-slots", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public OccupiedSlotsResponse occupiedSlots(
            @RequestParam Integer consultantId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return bookingService.findUnavailableTimeSlots(consultantId, date);
    }

    @GetMapping("/booking/form")
    public String form(@RequestParam(required = false) Integer packageId, Model model, Principal principal) {
        BookingForm bookingForm = new BookingForm();
        bookingForm.setEmail(principal.getName());
        catalogService.findPackageById(packageId).ifPresent(selectedPackage -> {
            bookingForm.setPackageId(selectedPackage.getId());
            bookingForm.setConsultantId(selectedPackage.getConsultant().getId());
        });
        model.addAttribute("bookingForm", bookingForm);
        addFormOptions(model);
        return "booking/form";
    }

    @PostMapping("/booking/save")
    public String save(
            @Valid @ModelAttribute("bookingForm") BookingForm bookingForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Principal principal) {
        bookingForm.setEmail(principal.getName());
        ConsultationPackage selectedPackage = bookingForm.getPackageId() == null
                ? null
                : catalogService.findPackageById(bookingForm.getPackageId()).orElse(null);
        Consultant selectedConsultant = bookingForm.getConsultantId() == null
                ? null
                : catalogService.findConsultantById(bookingForm.getConsultantId()).orElse(null);

        if (selectedPackage == null && bookingForm.getPackageId() != null) {
            bindingResult.rejectValue("packageId", "booking.package.invalid");
        }
        if (selectedConsultant == null && bookingForm.getConsultantId() != null) {
            bindingResult.rejectValue("consultantId", "booking.consultant.invalid");
        }
        if (selectedPackage != null && selectedConsultant != null
                && !Objects.equals(selectedPackage.getConsultant().getId(), selectedConsultant.getId())) {
            bindingResult.rejectValue("consultantId", "booking.consultant.packageMismatch");
        }

        if (bindingResult.hasErrors()) {
            addFormOptions(model);
            return "booking/form";
        }

        try {
            bookingService.create(bookingForm, selectedPackage, selectedConsultant, principal.getName());
        } catch (BookingSlotConflictException exception) {
            for (BookingSlotConflictException.SlotViolation violation : exception.getViolations()) {
                bindingResult.rejectValue("preferredTime", violation.getMessageCode());
            }
            addFormOptions(model);
            return "booking/form";
        }
        redirectAttributes.addFlashAttribute("bookingCreated", true);
        return "redirect:/booking/list";
    }

    @GetMapping("/booking/list")
    public String list(Model model, Principal principal) {
        model.addAttribute("bookings", bookingService.findByEmail(principal.getName()));
        return "booking/list";
    }

    @GetMapping("/booking/checkout")
    public String checkoutForm(Model model, Principal principal, RedirectAttributes redirectAttributes) {
        CartView cart = cartService.findCart(principal.getName());
        if (cart.getItems().isEmpty()) {
            redirectAttributes.addFlashAttribute("cartEmptyCheckout", true);
            return "redirect:/cart";
        }
        if (!cart.canCheckout()) {
            redirectAttributes.addFlashAttribute("cartUnavailableCheckout", true);
            return "redirect:/cart";
        }

        CheckoutForm checkoutForm = new CheckoutForm();
        checkoutForm.setFullName(bookingService.findContactName(principal.getName()));
        checkoutForm.setItems(cart.getItems().stream().map(this::newCheckoutItem).toList());
        model.addAttribute("cart", cart);
        model.addAttribute("checkoutForm", checkoutForm);
        return "booking/checkout";
    }

    @PostMapping("/booking/checkout")
    public String checkout(
            @Valid @ModelAttribute("checkoutForm") CheckoutForm checkoutForm,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes,
            Principal principal) {
        CartView cart = cartService.findCart(principal.getName());
        if (cart.getItems().isEmpty() || !cart.canCheckout()) {
            redirectAttributes.addFlashAttribute("cartUnavailableCheckout", true);
            return "redirect:/cart";
        }
        if (checkoutForm.getItems() == null || checkoutForm.getItems().size() != cart.getItems().size()) {
            redirectAttributes.addFlashAttribute("cartChangedCheckout", true);
            return "redirect:/cart";
        }
        if (bindingResult.hasErrors()) {
            model.addAttribute("cart", cart);
            return "booking/checkout";
        }

        try {
            List<BookingRecord> createdBookings = bookingService.createFromCart(checkoutForm, principal.getName());
            redirectAttributes.addFlashAttribute("checkoutComplete", true);
            if (createdBookings != null && createdBookings.size() > 1) {
                redirectAttributes.addFlashAttribute("checkoutBookingCount", createdBookings.size());
            }
            return "redirect:/booking/list";
        } catch (BookingSlotConflictException exception) {
            for (BookingSlotConflictException.SlotViolation violation : exception.getViolations()) {
                int itemIndex = violation.getItemIndex() == null ? 0 : violation.getItemIndex();
                bindingResult.rejectValue("items[" + itemIndex + "].preferredTime", violation.getMessageCode());
            }
            model.addAttribute("cart", cart);
            return "booking/checkout";
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("cartChangedCheckout", true);
            return "redirect:/cart";
        }
    }

    private CheckoutItemForm newCheckoutItem(CartItem cartItem) {
        CheckoutItemForm itemForm = new CheckoutItemForm();
        itemForm.setCartItemId(cartItem.getId());
        return itemForm;
    }

    private void addFormOptions(Model model) {
        model.addAttribute("packages", catalogService.findAllActivePackages());
        model.addAttribute("consultants", catalogService.findAllConsultants());
    }
}
