package poly.asmjav203.controller;

import java.security.Principal;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.model.BookingDetail;
import poly.asmjav203.model.BookingStatus;
import poly.asmjav203.service.BookingService;

@Controller
@RequestMapping("/admin/bookings")
public class AdminBookingController {
    private final BookingService bookingService;

    public AdminBookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping
    public String list(@RequestParam(required = false) BookingStatus status, Model model) {
        model.addAttribute("bookings", bookingService.findAll(status));
        model.addAttribute("pendingCount", bookingService.countPending());
        model.addAttribute("selectedStatus", status == null ? "ALL" : status.name());
        return "admin/bookings/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable long id, Model model) {
        BookingDetail bookingDetail = bookingService.findDetailById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("bookingDetail", bookingDetail);
        return "admin/bookings/detail";
    }

    @PostMapping("/{id}/status")
    public String updateStatus(
            @PathVariable long id,
            @RequestParam BookingStatus status,
            @RequestParam(required = false) String note,
            @RequestParam(required = false) String returnTo,
            Principal principal,
            RedirectAttributes redirectAttributes) {
        return BookingDecisionSupport.handleStatusDecision(
                "/admin/bookings",
                id,
                note,
                returnTo,
                () -> bookingService.updateStatus(id, status, note, principal.getName()),
                redirectAttributes);
    }
}
