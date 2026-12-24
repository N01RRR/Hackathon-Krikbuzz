package com.krikbuzz.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "auth")
public record AuthProperties(String jwtSecret, long jwtMinutes, long rememberDays, boolean requireEmailConfirmation, long codeMinutes,
                             int maxCodeAttempts, long resendSeconds, String adminEmail, String adminPassword,
                             String adminName, Mail mail) {
    public record Mail(String host, int port, String username, String password, String from) {
    }
}
