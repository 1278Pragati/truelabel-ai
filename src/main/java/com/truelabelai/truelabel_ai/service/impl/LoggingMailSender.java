package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.config.MailProperties;
import com.truelabelai.truelabel_ai.service.MailSender;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Default development and testing implementation of {@link MailSender} that logs email
 * dispatches to SLF4J at INFO level instead of sending real network messages.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "false", matchIfMissing = true)
public class LoggingMailSender implements MailSender {

    private final MailProperties mailProperties;

    @Autowired
    public LoggingMailSender(MailProperties mailProperties) {
        this.mailProperties = mailProperties;
    }

    public LoggingMailSender() {
        this(new MailProperties());
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String resetToken) {
        String baseUrl = normalizedBaseUrl();
        log.info("[DEV MAIL] Password reset email queued for '{}' (endpoint: {}/reset-password; raw token redacted)",
                maskEmail(toEmail), baseUrl);
    }

    @Override
    public void sendVerificationEmail(String toEmail, String verificationToken) {
        String baseUrl = normalizedBaseUrl();
        log.info("[DEV MAIL] Email verification queued for '{}' (endpoint: {}/verify-email; raw token redacted)",
                maskEmail(toEmail), baseUrl);
    }

    private String normalizedBaseUrl() {
        return mailProperties != null && mailProperties.getFrontendBaseUrl() != null
                ? mailProperties.getFrontendBaseUrl().replaceAll("/+$", "")
                : "http://localhost:4200";
    }

    private String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return "***";
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***";
        }
        return email.charAt(0) + "***" + email.substring(at);
    }
}
