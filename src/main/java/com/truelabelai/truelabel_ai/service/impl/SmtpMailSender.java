package com.truelabelai.truelabel_ai.service.impl;

import com.truelabelai.truelabel_ai.config.MailProperties;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.service.MailSender;
import jakarta.annotation.PostConstruct;
import jakarta.mail.Authenticator;
import jakarta.mail.Message;
import jakarta.mail.MessagingException;
import jakarta.mail.PasswordAuthentication;
import jakarta.mail.Session;
import jakarta.mail.Transport;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Production SMTP {@link MailSender} implementation using Jakarta Mail with TLS enforcement.
 * Activated when {@code app.mail.enabled=true}.
 */
@Slf4j
@Service
@Primary
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.mail.enabled", havingValue = "true")
public class SmtpMailSender implements MailSender {

    private final MailProperties mailProperties;

    @PostConstruct
    void validateConfiguration() {
        if (mailProperties.getHost() == null || mailProperties.getHost().isBlank()) {
            throw new IllegalStateException("app.mail.host (SMTP_HOST) must be configured when app.mail.enabled=true");
        }
        if (mailProperties.getFrom() == null || mailProperties.getFrom().isBlank()) {
            throw new IllegalStateException("app.mail.from (MAIL_FROM) must be configured when app.mail.enabled=true");
        }
        if (!mailProperties.isStarttls() && !mailProperties.isSsl()) {
            throw new IllegalStateException("TLS must be enabled via app.mail.starttls=true or app.mail.ssl=true");
        }
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String resetToken) {
        String resetUrl = buildFrontendLink("/reset-password", resetToken);
        String subject = "TrueLabel AI — Reset your password";
        String body = """
                Hello,

                We received a request to reset the password for your TrueLabel AI account.
                Use the link below to choose a new password (valid for 30 minutes):

                %s

                If you did not request a password reset, you can safely ignore this email.

                — TrueLabel AI
                """.formatted(resetUrl);

        sendEmail(toEmail, subject, body, "password reset");
    }

    @Override
    public void sendVerificationEmail(String toEmail, String verificationToken) {
        String verifyUrl = buildFrontendLink("/verify-email", verificationToken);
        String subject = "TrueLabel AI — Verify your email address";
        String body = """
                Welcome to TrueLabel AI!

                Please verify your email address by opening the link below (valid for 24 hours):

                %s

                If you did not create a TrueLabel AI account, you can safely ignore this email.

                — TrueLabel AI
                """.formatted(verifyUrl);

        sendEmail(toEmail, subject, body, "email verification");
    }

    private void sendEmail(String toEmail, String subject, String textBody, String kind) {
        try {
            MimeMessage message = buildMessage(toEmail, subject, textBody);
            dispatch(message);
            log.info("Dispatched {} email via SMTP host {}", kind, mailProperties.getHost());
        } catch (MessagingException e) {
            log.error("Failed to send {} email via SMTP host {}: {}", kind, mailProperties.getHost(), e.getMessage());
            throw new ExternalServiceException("Failed to send " + kind + " email", e);
        }
    }

    MimeMessage buildMessage(String toEmail, String subject, String textBody) throws MessagingException {
        Session session = createSession();
        MimeMessage message = new MimeMessage(session);
        message.setFrom(new InternetAddress(mailProperties.getFrom().trim()));
        message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(toEmail.trim(), false));
        message.setSubject(subject, StandardCharsets.UTF_8.name());
        message.setText(textBody, StandardCharsets.UTF_8.name());
        return message;
    }

    protected void dispatch(MimeMessage message) throws MessagingException {
        Transport.send(message);
    }

    Session createSession() {
        Properties props = new Properties();
        props.put("mail.transport.protocol", "smtp");
        props.put("mail.smtp.host", mailProperties.getHost().trim());
        props.put("mail.smtp.port", String.valueOf(mailProperties.getPort()));
        props.put("mail.smtp.auth", String.valueOf(mailProperties.isAuth()));
        props.put("mail.smtp.connectiontimeout", String.valueOf(mailProperties.getConnectTimeoutMs()));
        props.put("mail.smtp.timeout", String.valueOf(mailProperties.getReadTimeoutMs()));
        props.put("mail.smtp.writetimeout", String.valueOf(mailProperties.getReadTimeoutMs()));
        props.put("mail.smtp.ssl.checkserveridentity", "true");
        props.put("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3");

        if (mailProperties.isStarttls()) {
            props.put("mail.smtp.starttls.enable", "true");
            props.put("mail.smtp.starttls.required", "true");
        }
        if (mailProperties.isSsl()) {
            props.put("mail.smtp.ssl.enable", "true");
        }

        if (mailProperties.isAuth() && mailProperties.getUsername() != null && !mailProperties.getUsername().isBlank()) {
            return Session.getInstance(props, new Authenticator() {
                @Override
                protected PasswordAuthentication getPasswordAuthentication() {
                    return new PasswordAuthentication(
                            mailProperties.getUsername(),
                            mailProperties.getPassword() != null ? mailProperties.getPassword() : ""
                    );
                }
            });
        }
        return Session.getInstance(props);
    }

    String buildFrontendLink(String path, String token) {
        String baseUrl = mailProperties.getFrontendBaseUrl() != null && !mailProperties.getFrontendBaseUrl().isBlank()
                ? mailProperties.getFrontendBaseUrl().trim().replaceAll("/+$", "")
                : "http://localhost:4200";
        String encodedToken = URLEncoder.encode(token != null ? token : "", StandardCharsets.UTF_8);
        return baseUrl + path + "?token=" + encodedToken;
    }
}
