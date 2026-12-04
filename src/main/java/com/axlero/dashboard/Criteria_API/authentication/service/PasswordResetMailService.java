package com.axlero.dashboard.Criteria_API.authentication.service;

import com.axlero.dashboard.Criteria_API.authentication.event.PasswordResetRequestedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Sends the reset link (Mailtrap SMTP for now, see spring.mail.* in application.yml).
 * Runs on the "mailExecutor" thread after the token row is committed, so the HTTP answer never waits for SMTP and
 * a mail failure can never change the 202. Neither the token nor the address is ever logged.
 */
@Slf4j
@Service
public class PasswordResetMailService {

    private final JavaMailSender mailSender;
    private final boolean enabled;
    private final String from;
    private final String linkTemplate;

    public PasswordResetMailService(JavaMailSender mailSender,
                                    @Value("${app.mail.enabled}") boolean enabled,
                                    @Value("${app.mail.from}") String from,
                                    @Value("${app.password-reset.link-template}") String linkTemplate) {
        this.mailSender = mailSender;
        this.enabled = enabled;
        this.from = from;
        this.linkTemplate = linkTemplate;
    }

    @Async("mailExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onPasswordResetRequested(PasswordResetRequestedEvent event) {
        send(event.email(), event.displayName(), event.rawToken());
    }

    void send(String to, String displayName, String rawToken) {
        if (!enabled) {
            log.info("Mail is disabled (app.mail.enabled=false): password reset mail not sent");
            return;
        }
        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(to);
            message.setSubject("Reset your Axlero Dashboard password");
            message.setText(body(displayName, link(rawToken)));
            mailSender.send(message);
        } catch (RuntimeException e) {
            // class name only: the exception message can contain the address
            log.warn("Password reset mail could not be sent ({})", e.getClass().getSimpleName());
        }
    }

    String link(String rawToken) {
        return linkTemplate.replace("{token}", URLEncoder.encode(rawToken, StandardCharsets.UTF_8));
    }

    private static String body(String displayName, String link) {
        String name = displayName == null ? "" : displayName.replaceAll("[\\r\\n]", " ").trim();
        return "Hi " + name + ",\n\n"
                + "We received a request to unlock or reset the password of your Axlero Dashboard account.\n"
                + "Open this link to choose a new password. It works once and expires in 15 minutes:\n\n"
                + link + "\n\n"
                + "If you did not ask for this, ignore this e-mail. Your password stays unchanged.\n";
    }
}
