package poly.asmjav203.config;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import poly.asmjav203.service.AccountService;
import poly.asmjav203.support.Roles;

@Configuration
public class SecurityConfig {
    public static final String REMEMBER_ME_PARAMETER = "remember-me";
    public static final String DEFAULT_REMEMBER_ME_COOKIE = "careerpath_remember_me";
    public static final int DEFAULT_REMEMBER_ME_VALIDITY_SECONDS = 14 * 24 * 60 * 60;

    private final String rememberMeKey;
    private final String rememberMeCookieName;
    private final int rememberMeValiditySeconds;
    private final boolean secureCookie;

    public SecurityConfig(
            @Value("${app.security.remember-me.key:careerpath-local-dev-remember-me-key}") String rememberMeKey,
            @Value("${app.security.remember-me.cookie-name:" + DEFAULT_REMEMBER_ME_COOKIE + "}") String rememberMeCookieName,
            @Value("${app.security.remember-me.validity-seconds:" + DEFAULT_REMEMBER_ME_VALIDITY_SECONDS + "}") int rememberMeValiditySeconds,
            @Value("${server.servlet.session.cookie.secure:false}") boolean secureCookie) {
        this.rememberMeKey = rememberMeKey;
        this.rememberMeCookieName = rememberMeCookieName;
        this.rememberMeValiditySeconds = rememberMeValiditySeconds;
        this.secureCookie = secureCookie;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<AccountService> accountServiceProvider,
            ObjectProvider<UserDetailsService> userDetailsServiceProvider) throws Exception {
        AccountService accountService = accountServiceProvider.getIfAvailable();
        UserDetailsService userDetailsService = accountService != null
                ? accountService
                : userDetailsServiceProvider.getIfUnique();
        if (userDetailsService != null) {
            http.userDetailsService(userDetailsService);
        }
        http.authorizeHttpRequests(authorize -> authorize
                        .requestMatchers(
                                "/",
                                "/home/**",
                                "/consultation/**",
                                "/login",
                                "/register",
                                "/forgot-password",
                                "/reset-password",
                                "/css/**",
                                "/js/**",
                                "/images/**",
                                "/system/status",
                                "/error",
                                "/favicon.ico")
                        .permitAll()
                        .requestMatchers("/booking/**", "/cart", "/cart/**").hasRole(Roles.STUDENT)
                        .requestMatchers("/consultant/**").hasAnyRole(Roles.CONSULTANT, Roles.ADMIN)
                        .requestMatchers("/admin/**").hasRole(Roles.ADMIN)
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .failureUrl("/login?error")
                        .defaultSuccessUrl("/home/index", false)
                        .permitAll())
                .rememberMe(remember -> {
                    remember.key(rememberMeKey)
                            .rememberMeParameter(REMEMBER_ME_PARAMETER)
                            .rememberMeCookieName(rememberMeCookieName)
                            .tokenValiditySeconds(rememberMeValiditySeconds)
                            .useSecureCookie(secureCookie);
                    if (userDetailsService != null) {
                        remember.userDetailsService(userDetailsService);
                    }
                })
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout")
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID", rememberMeCookieName)
                        .permitAll())
                .headers(headers -> headers
                        .contentSecurityPolicy(policy -> policy.policyDirectives(
                                "default-src 'self'; style-src 'self' https://cdn.jsdelivr.net; "
                                        + "img-src 'self' data:; font-src 'self' data:; object-src 'none'; "
                                        + "base-uri 'self'; frame-ancestors 'none'; form-action 'self'")));
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
