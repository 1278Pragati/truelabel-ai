package com.truelabelai.truelabel_ai.service;

import com.truelabelai.truelabel_ai.config.MailProperties;
import com.truelabelai.truelabel_ai.exception.ExternalServiceException;
import com.truelabelai.truelabel_ai.service.impl.SmtpMailSender;
import jakarta.mail.MessagingException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SmtpMailSenderTest {

    private MailProperties validProps() {
        MailProperties props = new MailProperties();
        props.setEnabled(true);
        props.setHost("smtp.example.com");
        props.setPort(587);
        props.setUsername("mailer");
        props.setPassword("secret");
        props.setFrom("no-reply@truelabel.ai");
        props.setFrontendBaseUrl("https://app.truelabel.ai/");
        props.setStarttls(true);
        return props;
    }

    @Test
    @DisplayName("Builds password reset email with TLS session and normalized frontend link")
    void testSendPasswordResetEmail() throws Exception {
        List<MimeMessage> sent = new ArrayList<>();
        SmtpMailSender sender = new SmtpMailSender(validProps()) {
            @Override
            protected void dispatch(MimeMessage message) {
                sent.add(message);
            }
        };

        sender.sendPasswordResetEmail("user@example.com", "abc 123");

        assertEquals(1, sent.size());
        MimeMessage msg = sent.get(0);
        assertEquals("TrueLabel AI — Reset your password", msg.getSubject());
        assertEquals("user@example.com", msg.getAllRecipients()[0].toString());
        assertEquals("no-reply@truelabel.ai", msg.getFrom()[0].toString());
        String body = (String) msg.getContent();
        assertTrue(body.contains("https://app.truelabel.ai/reset-password?token=abc+123"));

        Session session = msg.getSession();
        assertEquals("true", session.getProperty("mail.smtp.starttls.enable"));
        assertEquals("true", session.getProperty("mail.smtp.starttls.required"));
        assertEquals("true", session.getProperty("mail.smtp.ssl.checkserveridentity"));
    }

    @Test
    @DisplayName("Builds verification email with verify-email link")
    void testSendVerificationEmail() throws Exception {
        List<MimeMessage> sent = new ArrayList<>();
        SmtpMailSender sender = new SmtpMailSender(validProps()) {
            @Override
            protected void dispatch(MimeMessage message) {
                sent.add(message);
            }
        };

        sender.sendVerificationEmail("new@example.com", "verify-tok-1");

        assertEquals(1, sent.size());
        MimeMessage msg = sent.get(0);
        assertEquals("TrueLabel AI — Verify your email address", msg.getSubject());
        String body = (String) msg.getContent();
        assertTrue(body.contains("https://app.truelabel.ai/verify-email?token=verify-tok-1"));
    }

    @Test
    @DisplayName("Wraps MessagingException in ExternalServiceException")
    void testWrapsMessagingException() {
        SmtpMailSender sender = new SmtpMailSender(validProps()) {
            @Override
            protected void dispatch(MimeMessage message) throws MessagingException {
                throw new MessagingException("SMTP connection refused");
            }
        };

        assertThrows(ExternalServiceException.class,
                () -> sender.sendVerificationEmail("user@example.com", "tok"));
    }
}
