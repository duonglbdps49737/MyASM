package poly.asmjav203.controller;

import java.util.function.Supplier;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import poly.asmjav203.model.BookingDecisionResult;
import poly.asmjav203.service.BookingService;
import poly.asmjav203.support.Texts;

/** Shared POST decision validation and flash-message handling for Admin and Consultant booking portals. */
final class BookingDecisionSupport {
    private BookingDecisionSupport() {
    }

    static String handleStatusDecision(
            String basePath,
            long bookingId,
            String note,
            String returnTo,
            Supplier<BookingDecisionResult> decisionAction,
            RedirectAttributes redirectAttributes) {
        String redirectPath = "detail".equals(returnTo)
                ? "redirect:" + basePath + "/" + bookingId
                : "redirect:" + basePath;
        String normalizedNote = Texts.trimToNull(note);
        if (normalizedNote != null && normalizedNote.length() > BookingService.MAX_STATUS_NOTE_LENGTH) {
            redirectAttributes.addFlashAttribute("bookingNoteTooLong", true);
            return redirectPath;
        }
        BookingDecisionResult result = decisionAction.get();
        String flashKey = switch (result == null ? BookingDecisionResult.STALE : result) {
            case UPDATED -> "bookingStatusUpdated";
            case SLOT_CONFLICT -> "bookingSlotConflict";
            case CONSULTANT_APPROVAL_REQUIRED -> "bookingConsultantApprovalRequired";
            case STALE -> "bookingStatusStale";
        };
        redirectAttributes.addFlashAttribute(flashKey, true);
        return redirectPath;
    }
}
