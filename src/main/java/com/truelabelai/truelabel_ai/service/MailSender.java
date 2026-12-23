package com.truelabelai.truelabel_ai.service;

/**
 * Service interface for dispatching transactional emails such as password reset
 * links and email address verification tokens.
 * <p>
 * Extension Point:
 * For production deployments with SMTP or transactional email providers (e.g. AWS SES,
 * SendGrid, Mailgun, Postmark), implement this interface using Spring's {@code JavaMailSender}
 * or provider SDK, and annotate it with {@code @Primary} or {@code @Service}.
 */
public interface MailSender {

    /**
     * Sends a password reset notification containing the one-time reset token/link.
     *
     * @param toEmail recipient email address
     * @param resetToken raw one-time password reset token
     */
    void sendPasswordResetEmail(String toEmail, String resetToken);

    /**
     * Sends an email verification notification containing the verification token/link.
     *
     * @param toEmail recipient email address
     * @param verificationToken raw verification token
     */
    void sendVerificationEmail(String toEmail, String verificationToken);
}
