package poly.asmjav203.config;

import java.nio.file.Path;
import java.time.Clock;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.i18n.LocaleChangeInterceptor;
import org.springframework.web.servlet.i18n.SessionLocaleResolver;
import poly.asmjav203.model.ConsultationTimeSlot;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final String uploadImagesDir;
    private final ObjectProvider<LogInterceptor> logInterceptorProvider;

    public WebConfig(
            @Value("${app.upload.images-dir:uploads/images}") String uploadImagesDir,
            ObjectProvider<LogInterceptor> logInterceptorProvider) {
        this.uploadImagesDir = uploadImagesDir;
        this.logInterceptorProvider = logInterceptorProvider;
    }

    @Bean
    public Clock businessClock() {
        return Clock.system(ConsultationTimeSlot.BUSINESS_ZONE);
    }

    @Bean
    public LocaleResolver localeResolver() {
        SessionLocaleResolver resolver = new SessionLocaleResolver();
        resolver.setDefaultLocale(Locale.forLanguageTag("vi"));
        return resolver;
    }

    @Bean
    public LocaleChangeInterceptor localeChangeInterceptor() {
        LocaleChangeInterceptor interceptor = new LocaleChangeInterceptor();
        interceptor.setParamName("lang");
        return interceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(localeChangeInterceptor());
        LogInterceptor logInterceptor = logInterceptorProvider.getIfAvailable();
        if (logInterceptor != null) {
            registry.addInterceptor(logInterceptor)
                    .addPathPatterns("/**")
                    .excludePathPatterns("/css/**", "/js/**", "/images/**", "/favicon.ico", "/error");
        }
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = Path.of(uploadImagesDir).toAbsolutePath().normalize().toUri().toString();
        if (!location.endsWith("/")) {
            location += "/";
        }
        registry.addResourceHandler("/images/uploads/**")
                .addResourceLocations(location);
    }
}
