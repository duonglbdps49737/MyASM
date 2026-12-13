package poly.asmjav203.service;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import poly.asmjav203.support.Texts;

/**
 * Asynchronous background email queue backed by {@link JavaMailSender} and {@code @Scheduled}
 * (Slide 8). Sends via SMTP when {@code spring.mail.host} is configured; otherwise logs a clear
 * dev preview so local testing works without SMTP credentials.
 */
@Service
public class MailService {
    private static final Logger logger = LoggerFactory.getLogger(MailService.class);
    private static final int MAX_QUEUE_SIZE = 500;

    private final Queue<MailMessage> queue = new ConcurrentLinkedQueue<>();
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String fromAddress;
    private final String mailPassword;
    private final boolean smtpAuth;

    @Autowired
    public MailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${spring.mail.password:}") String mailPassword,
            @Value("${spring.mail.properties.mail.smtp.auth:false}") boolean smtpAuth) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = Texts.trimToEmpty(mailHost);
        this.fromAddress = Texts.trimToEmpty(mailUsername);
        this.mailPassword = Texts.trimToEmpty(mailPassword);
        this.smtpAuth = smtpAuth;
    }

    MailService(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            String mailHost,
            String fromAddress) {
        this(mailSenderProvider, mailHost, fromAddress, "", false);
    }

    /** Queues an HTML email for background delivery so HTTP requests stay fast. */
    public void push(String to, String subject, String htmlBody, String devSummary) {
        push(to, subject, null, htmlBody, devSummary);
    }

    /** Queues a multipart (plain-text + HTML) email for better deliverability in Gmail/Outlook. */
    public void push(String to, String subject, String plainText, String htmlBody, String devSummary) {
        if (Texts.trimToEmpty(to).isEmpty()) {
            return;
        }
        if (queue.size() >= MAX_QUEUE_SIZE) {
            logger.warn("Mail queue is full ({} messages); dropping outbound message.", MAX_QUEUE_SIZE);
            return;
        }
        queue.offer(new MailMessage(to.trim(), subject, Texts.trimToNull(plainText), htmlBody, devSummary));
    }

    /** Background worker draining queued emails every 2 seconds. */
    @Scheduled(fixedDelay = 2000)
    public void processQueue() {
        MailMessage message;
        while ((message = queue.poll()) != null) {
            deliver(message);
        }
    }

    int queuedCount() {
        return queue.size();
    }

    private void deliver(MailMessage message) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        boolean missingAuthCredentials = smtpAuth && (fromAddress.isEmpty() || mailPassword.isEmpty());
        if (mailHost.isEmpty() || sender == null || missingAuthCredentials) {
            if (missingAuthCredentials) {
                logger.warn("[MAIL-DEV] SMTP host '{}' requires MAIL_USERNAME and MAIL_PASSWORD (fill them in .env or Run Configuration).", mailHost);
            }
            logger.info("[MAIL-DEV] to={} subject=\"{}\" info={}",
                    message.to(), message.subject(), message.devSummary());
            return;
        }
        String effectiveFrom = fromAddress.isEmpty() ? "no-reply@careerpath.local" : fromAddress;
        try {
            MimeMessage mime = sender.createMimeMessage();
            boolean hasPlainText = message.plainText() != null;
            MimeMessageHelper helper = new MimeMessageHelper(mime, hasPlainText, StandardCharsets.UTF_8.name());
            helper.setFrom(effectiveFrom, "CareerPath");
            helper.setTo(message.to());
            helper.setSubject(message.subject());
            if (hasPlainText) {
                helper.setText(message.plainText(), message.htmlBody());
            } else {
                helper.setText(message.htmlBody(), true);
            }
            sender.send(mime);
            logger.info("[MAIL] Sent email to={} subject=\"{}\"", message.to(), message.subject());
        } catch (MessagingException | MailException | UnsupportedEncodingException exception) {
            logger.error("[MAIL] Failed to send email to={} subject=\"{}\"", message.to(), message.subject(), exception);
        }
    }

    public record MailMessage(String to, String subject, String plainText, String htmlBody, String devSummary) {
    }
}
