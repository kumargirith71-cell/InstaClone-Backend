package com.example.Instagram.service;

import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class EmailService {

    @Autowired(required = false)
    private JavaMailSender mailSender;

    public void sendRegistrationOtp(String toEmail, String name, String otp) {
        String subject = "Your Instagram Verification Code: " + otp;
        String html = buildEmailTemplate(
                name != null && !name.isBlank() ? name : "User",
                otp,
                "verify your email address and activate your Instagram account"
        );
        send(toEmail, subject, html, otp, "REGISTRATION");
    }

    public void sendForgotPasswordOtp(String toEmail, String name, String otp) {
        String subject = "Instagram Password Reset Code: " + otp;
        String html = buildEmailTemplate(
                name != null && !name.isBlank() ? name : "User",
                otp,
                "reset your Instagram account password"
        );
        send(toEmail, subject, html, otp, "FORGOT_PASSWORD");
    }

    private void send(String toEmail, String subject, String htmlContent, String otp, String type) {
        // Always log OTP prominently in console for developer/tester access
        log.info("=================================================================");
        log.info("[EMAIL OTP DISPATCH] Action: {} | To: {} | Code: {}", type, toEmail, otp);
        log.info("=================================================================");

        if (mailSender != null) {
            try {
                MimeMessage message = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
                helper.setTo(toEmail);
                helper.setSubject(subject);
                helper.setText(htmlContent, true);
                helper.setFrom("Instagram Clone <girithkumar2803@gmail.com>");
                mailSender.send(message);
                log.info("[EMAIL OTP DISPATCH] Successfully sent email via SMTP to {}", toEmail);
            } catch (Exception ex) {
                log.warn("[EMAIL OTP DISPATCH] SMTP dispatch failed (console code is active): {}", ex.getMessage());
            }
        } else {
            log.info("[EMAIL OTP DISPATCH] JavaMailSender not configured; simulated email dispatch complete.");
        }
    }

    private String buildEmailTemplate(String name, String otp, String purpose) {
        return "<!DOCTYPE html>"
                + "<html>"
                + "<head><meta charset='UTF-8'></head>"
                + "<body style='margin:0;padding:24px;background-color:#fafafa;font-family:-apple-system,BlinkMacSystemFont,\"Segoe UI\",Roboto,Helvetica,Arial,sans-serif;color:#262626;'>"
                + "<div style='max-width:440px;margin:0 auto;background:#ffffff;border:1px solid #dbdbdb;border-radius:12px;padding:32px 24px;text-align:center;box-shadow:0 4px 12px rgba(0,0,0,0.05);'>"
                + "  <div style='margin-bottom:20px;font-size:28px;font-weight:700;letter-spacing:-0.5px;'>Instagram</div>"
                + "  <div style='font-size:16px;font-weight:600;margin-bottom:8px;'>Hi " + escapeHtml(name) + ",</div>"
                + "  <p style='font-size:14px;color:#737373;margin-bottom:24px;line-height:1.5;'>Please use the verification code below to " + purpose + ". This code expires in 5 minutes.</p>"
                + "  <div style='display:inline-block;padding:14px 28px;background:#f0f2f5;border:1px dashed #0095f6;border-radius:8px;font-size:32px;font-weight:700;letter-spacing:6px;color:#0095f6;margin-bottom:24px;'>"
                + otp
                + "  </div>"
                + "  <p style='font-size:12px;color:#8e8e8e;margin:0;line-height:1.4;'>If you didn't request this code, you can safely ignore this email.</p>"
                + "</div>"
                + "</body></html>";
    }

    private String escapeHtml(String input) {
        if (input == null) return "";
        return input.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#x27;");
    }
}
