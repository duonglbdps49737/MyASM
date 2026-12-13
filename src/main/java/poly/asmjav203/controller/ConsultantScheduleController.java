package poly.asmjav203.controller;

import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.format.annotation.DateTimeFormat;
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
import poly.asmjav203.model.Consultant;
import poly.asmjav203.service.BookingService;

@Controller
@RequestMapping("/consultant/schedule")
public class ConsultantScheduleController {
    private final BookingService bookingService;

    public ConsultantScheduleController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GetMapping
    public String list(
            @RequestParam(required = false) BookingStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            Principal principal,
            Model model) {
        String email = principal.getName();
        Optional<Consultant> consultantProfile = bookingService.findConsultantProfile(email);
        model.addAttribute("consultantProfile", consultantProfile.orElse(null));
        model.addAttribute(
                "bookings",
                consultantProfile.isPresent() ? bookingService.findForConsultant(email, status, date) : List.of());
        model.addAttribute(
                "pendingCount",
                consultantProfile.isPresent() ? bookingService.countPendingForConsultant(email) : 0L);
        model.addAttribute("selectedStatus", status == null ? "ALL" : status.name());
        model.addAttribute("selectedDate", date);
        return "consultant/schedule/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable long id, Principal principal, Model model) {
        String email = principal.getName();
        BookingDetail bookingDetail = bookingService.findDetailForConsultant(id, email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        model.addAttribute("consultantProfile", bookingService.findConsultantProfile(email).orElse(null));
        model.addAttribute("bookingDetail", bookingDetail);
        return "consultant/schedule/detail";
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
                "/consultant/schedule",
                id,
                note,
                returnTo,
                () -> bookingService.updateStatusForConsultant(id, status, note, principal.getName()),
                redirectAttributes);
    }
}
