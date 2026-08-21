package com.interview.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import jakarta.annotation.PostConstruct;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sends email over an HTTP API in production and Gmail SMTP locally.
 *
 * Render's free tier blocks outbound SMTP (ports 25/465/587), so a mail server is
 * not reachable from there at all — only HTTPS.
 *
 * Order is Brevo, then Mailjet, then SMTP. Brevo comes first deliberately: a
 * provider that accepts a message and silently drops it (which both do when the
 * sender is unverified) is indistinguishable from success, so the provider known
 * to deliver must win. Which one is active is logged at startup — without that,
 * a misrouted email looks exactly like a working one.
 */
@Service
public class EmailDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(EmailDeliveryService.class);
    private static final String BREVO_API_URL = "https://api.brevo.com/v3/smtp/email";
    private static final String MAILJET_API_URL = "https://api.mailjet.com/v3.1/send";

    @Autowired
    private JavaMailSender mailSender;

    @Autowired
    private RestTemplate restTemplate;

    @Value("${brevo.api.key:}")
    private String brevoApiKey;

    @Value("${brevo.sender.email:}")
    private String brevoSenderEmail;

    @Value("${brevo.sender.name:InterviewAI}")
    private String brevoSenderName;

    /** Where replies go (e.g. your Gmail). Brevo From may still show as *.brevosend.com */
    @Value("${brevo.reply-to.email:}")
    private String brevoReplyToEmail;

    @Value("${mailjet.api.key:}")
    private String mailjetApiKey;

    @Value("${mailjet.secret.key:}")
    private String mailjetSecretKey;

    @Value("${mailjet.sender.email:}")
    private String mailjetSenderEmail;

    @Value("${mailjet.sender.name:InterviewAI}")
    private String mailjetSenderName;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    public void sendPlainText(String to, String subject, String body) {
        if (useBrevo()) {
            sendViaBrevo(to, subject, body);
        } else if (useMailjet()) {
            sendViaMailjet(to, subject, body);
        } else {
            sendViaSmtp(to, subject, body);
        }
    }

    @PostConstruct
    void logActiveProvider() {
        log.info("Email provider: {}", activeProvider());
    }

    private String activeProvider() {
        if (useBrevo()) {
            return "Brevo (sender " + trimmed(brevoSenderEmail) + ")";
        }
        if (useMailjet()) {
            return "Mailjet (sender " + trimmed(mailjetSenderEmail) + ")";
        }
        if (StringUtils.hasText(trimmed(mailUsername))) {
            return "Gmail SMTP (" + trimmed(mailUsername) + ") - blocked on Render free tier";
        }
        return "NONE CONFIGURED - OTP email will fail";
    }

    public void validateConfiguration() {
        if (useBrevo()) {
            if (!StringUtils.hasText(trimmed(brevoSenderEmail))) {
                throw new IllegalStateException(
                        "BREVO_SENDER_EMAIL is not set on Render. Add your verified sender email."
                );
            }
            return;
        }

        if (useMailjet()) {
            if (!StringUtils.hasText(trimmed(mailjetSenderEmail))) {
                throw new IllegalStateException(
                        "MAILJET_SENDER_EMAIL is not set. Add the sender address verified in Mailjet."
                );
            }
            return;
        }

        if (!StringUtils.hasText(trimmed(mailUsername))) {
            throw new IllegalStateException(
                    "Email is not configured. For local dev, set spring.mail.username in application-local.properties. "
                            + "For production on Render, set BREVO_API_KEY and BREVO_SENDER_EMAIL."
            );
        }
        if (!StringUtils.hasText(trimmed(mailPassword))) {
            throw new IllegalStateException(
                    "Gmail App Password is not set. Update spring.mail.password in application-local.properties."
            );
        }
    }

    private boolean useBrevo() {
        return StringUtils.hasText(trimmed(brevoApiKey));
    }

    private boolean useMailjet() {
        return StringUtils.hasText(trimmed(mailjetApiKey))
                && StringUtils.hasText(trimmed(mailjetSecretKey));
    }

    private void sendViaMailjet(String to, String subject, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String credentials = trimmed(mailjetApiKey) + ":" + trimmed(mailjetSecretKey);
        headers.set("Authorization", "Basic " + Base64.getEncoder()
                .encodeToString(credentials.getBytes(StandardCharsets.UTF_8)));

        Map<String, Object> from = new HashMap<>();
        from.put("Email", trimmed(mailjetSenderEmail));
        from.put("Name", mailjetSenderName);

        Map<String, String> recipient = new HashMap<>();
        recipient.put("Email", to);

        Map<String, Object> message = new HashMap<>();
        message.put("From", from);
        message.put("To", List.of(recipient));
        message.put("Subject", subject);
        message.put("TextPart", body);

        String replyTo = resolveReplyTo();
        if (StringUtils.hasText(replyTo)) {
            Map<String, String> reply = new HashMap<>();
            reply.put("Email", replyTo);
            message.put("ReplyTo", reply);
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("Messages", List.of(message));

        try {
            restTemplate.postForEntity(
                    MAILJET_API_URL,
                    new HttpEntity<>(payload, headers),
                    String.class
            );
            log.info("OTP email sent via Mailjet to {}", to);
        } catch (HttpStatusCodeException e) {
            // The response body carries the actual reason - log it, because a generic
            // "could not send" tells nobody anything when this fails in production.
            log.error("Mailjet API error: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new IllegalStateException(
                    "Failed to send OTP email via Mailjet (" + e.getStatusCode() + "). "
                            + "Verify MAILJET_API_KEY, MAILJET_SECRET_KEY, and that "
                            + trimmed(mailjetSenderEmail) + " is a verified sender."
            );
        } catch (Exception e) {
            log.error("Mailjet email failed for {}", to, e);
            throw new IllegalStateException("Failed to send OTP email via Mailjet.");
        }
    }

    private void sendViaBrevo(String to, String subject, String body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("api-key", trimmed(brevoApiKey));

        Map<String, Object> sender = new HashMap<>();
        sender.put("name", brevoSenderName);
        sender.put("email", trimmed(brevoSenderEmail));

        Map<String, String> recipient = new HashMap<>();
        recipient.put("email", to);

        Map<String, Object> payload = new HashMap<>();
        payload.put("sender", sender);
        payload.put("to", List.of(recipient));
        payload.put("subject", subject);
        payload.put("textContent", body);

        String replyTo = resolveReplyTo();
        if (StringUtils.hasText(replyTo)) {
            Map<String, String> reply = new HashMap<>();
            reply.put("email", replyTo);
            reply.put("name", brevoSenderName);
            payload.put("replyTo", reply);
        }

        try {
            restTemplate.postForEntity(
                    BREVO_API_URL,
                    new HttpEntity<>(payload, headers),
                    String.class
            );
            log.info("OTP email sent via Brevo to {} (replyTo={})", to,
                    StringUtils.hasText(replyTo) ? replyTo : "none");
        } catch (HttpStatusCodeException e) {
            log.error("Brevo API error: {} {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new IllegalStateException(
                    "Failed to send OTP email via Brevo. Verify BREVO_API_KEY and that "
                            + trimmed(brevoSenderEmail) + " is verified in your Brevo account."
            );
        } catch (Exception e) {
            log.error("Brevo email failed for {}", to, e);
            throw new IllegalStateException(
                    "Failed to send OTP email via Brevo. Check BREVO_API_KEY on Render."
            );
        }
    }

    private void sendViaSmtp(String to, String subject, String body) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            helper.setFrom(new InternetAddress(trimmed(mailUsername), "InterviewAI"));
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(body, false);
            String replyTo = resolveReplyTo();
            helper.setReplyTo(StringUtils.hasText(replyTo) ? replyTo : trimmed(mailUsername));
            mailSender.send(message);
            log.info("OTP email sent via SMTP to {}", to);
        } catch (Exception e) {
            log.error("SMTP email failed for {}", to, e);
            throw new IllegalStateException("Failed to send OTP email. " + smtpErrorDetail(e));
        }
    }

    private String resolveReplyTo() {
        if (StringUtils.hasText(trimmed(brevoReplyToEmail))) {
            return trimmed(brevoReplyToEmail);
        }
        if (StringUtils.hasText(trimmed(mailUsername))) {
            return trimmed(mailUsername);
        }
        return "";
    }

    private String smtpErrorDetail(Exception e) {
        Throwable cause = e;
        while (cause != null) {
            String msg = cause.getMessage();
            if (msg != null) {
                if (msg.contains("Application-specific password required")) {
                    return "Gmail requires an App Password. Create one at https://myaccount.google.com/apppasswords";
                }
                if (msg.contains("Authentication failed") || msg.contains("535")) {
                    return "Gmail rejected the login. Regenerate your App Password.";
                }
                if (msg.contains("timeout") || msg.contains("Network is unreachable")) {
                    return "SMTP is blocked (Render free tier blocks port 587). "
                            + "Use BREVO_API_KEY on Render instead.";
                }
            }
            cause = cause.getCause();
        }
        return "Check your Gmail App Password in application-local.properties.";
    }

    private String trimmed(String value) {
        return value == null ? "" : value.trim();
    }
}
