package poly.asmjav203.controller;

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import poly.asmjav203.service.NotificationService;

@Controller
@RequestMapping("/notifications")
public class NotificationController {
    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping("/{id}/read")
    public String markReadAndOpen(@PathVariable long id, Principal principal) {
        String targetUrl = notificationService
                .markReadAndGetTargetUrl(id, principal.getName())
                .orElse("/home/index");
        return "redirect:" + NotificationService.sanitizeTargetUrl(targetUrl);
    }

    @PostMapping("/read-all")
    public String markAllRead(
            @RequestParam(value = "returnUrl", required = false) String returnUrl,
            Principal principal) {
        notificationService.markAllRead(principal.getName());
        return "redirect:" + NotificationService.sanitizeTargetUrl(returnUrl);
    }
}
