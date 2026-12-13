package poly.asmjav203.config;

import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.util.UriComponentsBuilder;
import poly.asmjav203.service.NotificationService;
import poly.asmjav203.support.Languages;
import poly.asmjav203.support.Roles;

@ControllerAdvice(annotations = Controller.class)
public class CurrentUserModelAdvice {
    private final ObjectProvider<NotificationService> notificationServiceProvider;

    public CurrentUserModelAdvice(ObjectProvider<NotificationService> notificationServiceProvider) {
        this.notificationServiceProvider = notificationServiceProvider;
    }

    @ModelAttribute
    public void addCurrentUser(Model model, Authentication authentication, HttpServletRequest request) {
        NotificationService notificationService = notificationServiceProvider.getIfAvailable();
        if (isSignedIn(authentication)) {
            String email = authentication.getName();
            model.addAttribute("currentUser", email);
            model.addAttribute("isAdmin", hasAuthority(authentication, Roles.ROLE_ADMIN));
            model.addAttribute("isStudent", hasAuthority(authentication, Roles.ROLE_STUDENT));
            model.addAttribute("isConsultant", hasAuthority(authentication, Roles.ROLE_CONSULTANT));
            if (notificationService != null) {
                model.addAttribute("notifications", notificationService.findRecentByEmail(email, Languages.current()));
                model.addAttribute("unreadNotificationCount", notificationService.countUnreadByEmail(email));
            } else {
                addEmptyNotifications(model);
            }
        } else {
            model.addAttribute("currentUser", null);
            model.addAttribute("isAdmin", false);
            model.addAttribute("isStudent", false);
            model.addAttribute("isConsultant", false);
            addEmptyNotifications(model);
        }

        model.addAttribute("languageViUrl", languageUrl(request, Languages.VI));
        model.addAttribute("languageEnUrl", languageUrl(request, Languages.EN));
        model.addAttribute("currentReturnUrl", currentReturnUrl(request));
    }

    private static boolean isSignedIn(Authentication authentication) {
        return authentication != null
                && authentication.isAuthenticated()
                && !(authentication instanceof AnonymousAuthenticationToken);
    }

    private static boolean hasAuthority(Authentication authentication, String authorityName) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authorityName.equals(authority.getAuthority()));
    }

    private static void addEmptyNotifications(Model model) {
        model.addAttribute("notifications", List.of());
        model.addAttribute("unreadNotificationCount", 0L);
    }

    private String currentReturnUrl(HttpServletRequest request) {
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            return "/home/index";
        }
        String path = request.getRequestURI();
        String query = request.getQueryString();
        String candidate = query == null || query.isBlank() ? path : path + "?" + query;
        return NotificationService.sanitizeTargetUrl(candidate);
    }

    private String languageUrl(HttpServletRequest request, String language) {
        String path = getPath(request);

        UriComponentsBuilder url = UriComponentsBuilder.fromPath(path);
        if ("GET".equalsIgnoreCase(request.getMethod())) {
            request.getParameterMap().forEach((name, values) -> {
                if (!"lang".equals(name)) {
                    for (String value : values) {
                        url.queryParam(name, value);
                    }
                }
            });
        }
        return url.queryParam("lang", language).build().encode().toUriString();
    }

    private static String getPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (!"GET".equalsIgnoreCase(request.getMethod())) {
            String contextPath = request.getContextPath() == null ? "" : request.getContextPath();
            String appPath = path.startsWith(contextPath) ? path.substring(contextPath.length()) : path;
            path = contextPath + switch (appPath) {
                case "/register" -> "/register";
                case "/forgot-password", "/reset-password" -> "/forgot-password";
                case "/booking/save" -> "/booking/form";
                case "/booking/checkout" -> "/booking/checkout";
                case "/account/profile" -> "/account/profile";
                case "/account/change-password" -> "/account/change-password";
                default -> "/home/index";
            };
        }
        return path;
    }
}
