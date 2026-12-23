package com.krikbuzz.auth;

import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Service;

/** Emails the verification code over SMTP. With no MAIL_HOST set, the code is printed in the backend console. */
@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private final AuthProperties props;
    private final AuthProperties.Mail cfg;
    private final JavaMailSenderImpl sender;

    public MailService(AuthProperties props) {
        this.props = props;
        this.cfg = props.mail();
        if (cfg == null || cfg.host() == null || cfg.host().isBlank()) {
            this.sender = null;
            return;
        }
        this.sender = new JavaMailSenderImpl();
        sender.setHost(cfg.host());
        sender.setPort(cfg.port());
        sender.setUsername(cfg.username());
        sender.setPassword(cfg.password());
        Properties p = sender.getJavaMailProperties();
        p.put("mail.smtp.auth", "true");
        p.put("mail.smtp.starttls.enable", "true");
        p.put("mail.smtp.connectiontimeout", "5000");
        p.put("mail.smtp.timeout", "10000");
    }

    /** Returns false when the email could not be sent, so the UI can tell the user to ask again. */
    public boolean sendCode(AppUser user, String code) {
        if (sender == null) {
            log.warn("Mail is not configured. Verification code for {}: {}", user.email(), code);
            return true;
        }
        try {
            String from = cfg.from() == null || cfg.from().isBlank() ? cfg.username() : cfg.from();
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom("Krikbuzz Live <" + from + ">");
            m.setTo(user.email());
            m.setSubject("Your Krikbuzz Live verification code");
            m.setText("Hi " + user.name() + ",\n\nYour verification code is: " + code + "\n\nIt works for "
                    + props.codeMinutes() + " minutes. If you did not sign up, you can ignore this email.");
            sender.send(m);
            return true;
        } catch (Exception e) {
            log.error("Could not send verification email to {}: {}", user.email(), e.getMessage());
            return false;
        }
    }
}
