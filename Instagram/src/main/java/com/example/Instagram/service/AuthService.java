
package com.example.Instagram.service;

import com.example.Instagram.config.JwtUtils;
import com.example.Instagram.dto.*;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final OtpRedisService otpRedisService;
    private final EmailService emailService;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final int MAX_RESENDS = 3;
    private static final int MAX_ATTEMPTS = 3;

    // -------------------------------------------------------------
    // HELPER METHODS
    // -------------------------------------------------------------

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeProfilePic(String profilePic) {
        if (profilePic == null || profilePic.isBlank()) {
            return null;
        }
        return profilePic.trim();
    }

    private String generateOtp() {
        return String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
    }

    /*
     * Redis atomic resend result:
     * 1, 2, 3 = Allowed
     * -1 = Cooldown active
     * -2 = Maximum resend limit reached
     */
    private long acquireResend(String prefix, String email) {

        long result = otpRedisService.tryAcquireResend(prefix, email);

        if (result == -1) {
            long remaining =
                    otpRedisService.getRemainingCooldownSeconds(prefix, email);

            throw new RuntimeException(
                    "Please wait " + remaining +
                            " seconds before requesting a new OTP."
            );
        }

        if (result == -2) {
            throw new RuntimeException(
                    "Maximum OTP resend limit (3) reached. Please try again after 20 minutes."
            );
        }

        return result;
    }

    /*
     * Redis atomic invalid-attempt result:
     * 1, 2 = Incorrect OTP
     * -1 = Already locked
     * -2 = Third incorrect attempt; lockout activated
     */
    private void handleInvalidOtp(String prefix, String email) {

        long attempts =
                otpRedisService.incrementInvalidAttempts(prefix, email);

        if (attempts == -1) {
            throw new RuntimeException(
                    "Account is temporarily locked. Please try again after " +
                            otpRedisService.getRemainingLockoutMinutes(prefix, email) +
                            " minute(s)."
            );
        }

        if (attempts == -2) {
            throw new RuntimeException(
                    "Maximum invalid attempts exceeded. Account locked for 20 minutes."
            );
        }

        long remaining = MAX_ATTEMPTS - attempts;

        throw new RuntimeException(
                "Invalid OTP. You have " + remaining + " attempt(s) remaining."
        );
    }

    private void checkLockout(String prefix, String email) {

        if (otpRedisService.isLockedOut(prefix, email)) {

            long remaining =
                    otpRedisService.getRemainingLockoutMinutes(prefix, email);

            throw new RuntimeException(
                    "Too many invalid attempts. Please try again after " +
                            remaining + " minute(s)."
            );
        }
    }

    // -------------------------------------------------------------
    // REGISTRATION WITH EMAIL OTP & REDIS
    // -------------------------------------------------------------

    /**
     * Sends registration OTP to the user's email.
     * Maximum 3 sends within 20 minutes.
     * 30-second cooldown between sends.
     */
    public OtpResponse sendRegistrationOtp(RegisterRequest request) {

        if (request.getUsername() == null ||
                request.getUsername().trim().length() < 3) {

            throw new RuntimeException(
                    "Username must be at least 3 characters"
            );
        }

        if (request.getEmail() == null ||
                !request.getEmail().contains("@")) {

            throw new RuntimeException(
                    "Please enter a valid email address"
            );
        }

        if (request.getPassword() == null ||
                request.getPassword().length() < 6) {

            throw new RuntimeException(
                    "Password must be at least 6 characters"
            );
        }

        String username = request.getUsername().trim();
        String email = normalizeEmail(request.getEmail());

        // 1. Check existing user details

        boolean usernameExists =
                userRepository.existsByUsername(username);

        boolean emailExists =
                userRepository.existsByEmail(email);

        if (usernameExists && emailExists) {
            throw new RuntimeException(
                    "Username and Email are already registered"
            );
        }

        if (usernameExists) {
            throw new RuntimeException("Username is already taken");
        }

        if (emailExists) {
            throw new RuntimeException("Email is already registered");
        }

        // 2. Check lockout

        checkLockout("reg", email);

        // 3. Atomically acquire resend permission

        long updatedCount = acquireResend("reg", email);

        // 4. Generate OTP

        String otp = generateOtp();

        // 5. Encode password before temporary Redis storage

        request.setUsername(username);
        request.setEmail(email);
        request.setProfilePic(normalizeProfilePic(request.getProfilePic()));

        request.setPassword(
                passwordEncoder.encode(request.getPassword())
        );

        // 6. Store OTP and registration data in Redis

        otpRedisService.saveRegistrationOtp(
                email,
                otp,
                request
        );

        // 7. Send email

        emailService.sendRegistrationOtp(
                email,
                request.getName(),
                otp
        );

        log.info("Registration OTP sent to {}", email);

        return OtpResponse.builder()
                .message("Verification OTP sent to " + email)
                .email(email)
                .resendCount(Math.toIntExact(updatedCount))
                .maxResends(MAX_RESENDS)
                .cooldownSeconds(30L)
                .build();
    }

    /**
     * Verifies registration OTP and creates the user.
     */
    @Transactional
    public AuthResponse verifyRegistrationOtp(
            VerifyOtpRequest request) {

        if (request.getEmail() == null ||
                request.getEmail().isBlank()) {

            throw new RuntimeException("Email is required");
        }

        if (request.getOtp() == null ||
                request.getOtp().isBlank()) {

            throw new RuntimeException(
                    "Please enter the 6-digit verification code"
            );
        }

        String email = normalizeEmail(request.getEmail());

        // 1. Check lockout

        checkLockout("reg", email);

        // 2. Fetch stored OTP

        String storedOtp =
                otpRedisService.getRegistrationOtp(email);

        if (storedOtp == null) {
            throw new RuntimeException(
                    "OTP has expired. Please request a new verification code."
            );
        }

        // 3. Verify OTP

        if (!storedOtp.equals(request.getOtp().trim())) {
            handleInvalidOtp("reg", email);
        }

        // 4. Retrieve pending registration data

        RegisterRequest pending =
                otpRedisService.getPendingRegistration(email);

        if (pending == null) {
            throw new RuntimeException(
                    "Registration session expired. Please submit your details again."
            );
        }

        // 5. Final database collision check

        String username = pending.getUsername().trim();

        if (userRepository.existsByUsername(username)) {
            throw new RuntimeException("Username is already taken");
        }

        if (userRepository.existsByEmail(email)) {
            throw new RuntimeException("Email is already registered");
        }

        // 6. Create user

        /*
         * Password is already BCrypt encoded before being
         * stored in Redis. Do not encode it again.
         */

        User user = User.builder()
                .username(username)
                .name(
                        pending.getName() != null &&
                                !pending.getName().isBlank()
                                ? pending.getName().trim()
                                : username
                )
                .email(email)
                .password(pending.getPassword())
                .profilePic(normalizeProfilePic(pending.getProfilePic()))
                .bio("Welcome to my Instagram!")
                .provider("LOCAL")
                .build();

        user = userRepository.saveAndFlush(user);

        // 7. Clear Redis data after successful registration

        otpRedisService.clearRegistrationData(email);

        // 8. Generate JWT

        String token = jwtUtils.generateToken(user.getUsername());

        return AuthResponse.builder()
                .token(token)
                .id(user.getId())
                .username(user.getUsername())
                .name(user.getName())
                .email(user.getEmail())
                .profilePic(user.getProfilePic())
                .build();
    }

    // -------------------------------------------------------------
    // DIRECT REGISTRATION
    // -------------------------------------------------------------

    @Transactional
    public AuthResponse register(RegisterRequest request) {

        if (userRepository.existsByUsername(request.getUsername())) {
            throw new RuntimeException("Username is already taken");
        }

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Email is already registered");
        }

        User user = User.builder()
                .username(request.getUsername())
                .name(
                        request.getName() != null
                                ? request.getName()
                                : request.getUsername()
                )
                .email(normalizeEmail(request.getEmail()))
                .password(passwordEncoder.encode(request.getPassword()))
                .profilePic(normalizeProfilePic(request.getProfilePic()))
                .bio("Welcome to my Instagram!")
                .provider("LOCAL")
                .build();

        user = userRepository.saveAndFlush(user);

        String token = jwtUtils.generateToken(user.getUsername());

        return AuthResponse.builder()
                .token(token)
                .id(user.getId())
                .username(user.getUsername())
                .name(user.getName())
                .email(user.getEmail())
                .profilePic(user.getProfilePic())
                .build();
    }

    // -------------------------------------------------------------
    // FORGOT PASSWORD WITH EMAIL OTP & REDIS
    // -------------------------------------------------------------

    /**
     * Sends forgot-password OTP.
     * Maximum 3 sends within 20 minutes.
     */
    public OtpResponse sendForgotPasswordOtp(
            ForgotPasswordRequest request) {

        if (request.getEmail() == null ||
                request.getEmail().isBlank()) {

            throw new RuntimeException(
                    "Please enter your email or username"
            );
        }

        String input = normalizeEmail(request.getEmail());

        User user = userRepository.findByEmail(input)
                .or(() -> userRepository.findByUsername(input))
                .orElseThrow(() ->
                        new RuntimeException(
                                "No account found with this email or username"
                        )
                );

        if ("GOOGLE".equalsIgnoreCase(user.getProvider())
                && user.getPassword() == null) {

            throw new RuntimeException(
                    "This account is registered via Google. Please log in with Google."
            );
        }

        String email = normalizeEmail(user.getEmail());

        // 1. Check lockout

        checkLockout("forgot", email);

        // 2. Atomically acquire resend permission

        long updatedCount = acquireResend("forgot", email);

        // 3. Generate OTP

        String otp = generateOtp();

        // 4. Store OTP in Redis

        otpRedisService.saveForgotPasswordOtp(email, otp);

        // 5. Send email

        emailService.sendForgotPasswordOtp(
                email,
                user.getName(),
                otp
        );

        log.info("Forgot password OTP sent to {}", email);

        return OtpResponse.builder()
                .message("Password reset code sent to " + email)
                .email(email)
                .resendCount(Math.toIntExact(updatedCount))
                .maxResends(MAX_RESENDS)
                .cooldownSeconds(30L)
                .build();
    }

    // -------------------------------------------------------------
    // RESET PASSWORD
    // -------------------------------------------------------------

    /**
     * Verifies OTP and resets the password.
     */
    @Transactional
    public Map<String, Object> resetPassword(
            ResetPasswordRequest request) {

        if (request.getEmail() == null ||
                request.getEmail().isBlank()) {

            throw new RuntimeException("Email is required");
        }

        if (request.getOtp() == null ||
                request.getOtp().isBlank()) {

            throw new RuntimeException(
                    "Please enter the 6-digit verification code"
            );
        }

        if (request.getNewPassword() == null ||
                request.getNewPassword().length() < 6) {

            throw new RuntimeException(
                    "New password must be at least 6 characters"
            );
        }

        String input = normalizeEmail(request.getEmail());

        User user = userRepository.findByEmail(input)
                .or(() -> userRepository.findByUsername(input))
                .orElseThrow(() ->
                        new RuntimeException(
                                "No account found with this email or username"
                        )
                );

        String email = normalizeEmail(user.getEmail());

        // 1. Check lockout

        checkLockout("forgot", email);

        // 2. Fetch OTP

        String storedOtp =
                otpRedisService.getForgotPasswordOtp(email);

        if (storedOtp == null) {
            throw new RuntimeException(
                    "OTP has expired. Please request a new code."
            );
        }

        // 3. Verify OTP

        if (!storedOtp.equals(request.getOtp().trim())) {
            handleInvalidOtp("forgot", email);
        }

        // 4. Update password

        user.setPassword(
                passwordEncoder.encode(request.getNewPassword())
        );

        userRepository.saveAndFlush(user);

        // 5. Clear Redis data

        otpRedisService.clearForgotPassword(email);

        log.info("Password reset successfully for {}", email);

        return Map.of(
                "message",
                "Password reset successfully. You can now log in."
        );
    }

    // -------------------------------------------------------------
    // LOGIN
    // -------------------------------------------------------------

    public AuthResponse login(AuthRequest request) {

        if (request.getUsername() == null ||
                request.getUsername().isBlank() ||
                request.getPassword() == null ||
                request.getPassword().isBlank()) {

            throw new RuntimeException("Invalid credentials");
        }

        String input = request.getUsername().trim();

        User user = userRepository.findByUsername(input)
                .or(() -> userRepository.findByEmail(
                        normalizeEmail(input)
                ))
                .orElseThrow(() ->
                        new RuntimeException("Invalid credentials")
                );

        if (user.getPassword() == null) {
            throw new RuntimeException(
                    "This account was registered via Google. Please sign in with Google."
            );
        }

        if (!passwordEncoder.matches(
                request.getPassword(),
                user.getPassword()
        )) {
            throw new RuntimeException("Invalid credentials");
        }

        String token = jwtUtils.generateToken(user.getUsername());

        return AuthResponse.builder()
                .token(token)
                .id(user.getId())
                .username(user.getUsername())
                .name(user.getName())
                .email(user.getEmail())
                .profilePic(user.getProfilePic())
                .build();
    }

    // -------------------------------------------------------------
    // GOOGLE OAUTH2 LOGIN
    // -------------------------------------------------------------

    @Transactional
    public AuthResponse processOAuth2Login(
            String email,
            String name,
            String picture,
            String googleId) {

        if (email == null || email.isBlank()) {
            throw new RuntimeException(
                    "Email is required for Google login"
            );
        }

        email = normalizeEmail(email);

        String baseUsername = email.split("@")[0]
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-zA-Z0-9_]", "_");

        Optional<User> userOpt =
                userRepository.findByEmail(email);

        User user;

        if (userOpt.isPresent()) {

            user = userOpt.get();

            if (picture != null &&
                    (user.getProfilePic() == null ||
                            user.getProfilePic().startsWith("/images"))) {

                user.setProfilePic(picture);

                user = userRepository.saveAndFlush(user);
            }

        } else {

            String finalUsername = baseUsername;

            int counter = 1;

            while (userRepository.existsByUsername(finalUsername)) {
                finalUsername = baseUsername + counter++;
            }

            user = User.builder()
                    .username(finalUsername)
                    .name(
                            name != null && !name.isBlank()
                                    ? name
                                    : finalUsername
                    )
                    .email(email)
                    .profilePic(picture)
                    .bio("Hey there! I joined Instagram via Google.")
                    .provider("GOOGLE")
                    .providerId(googleId)
                    .build();

            user = userRepository.saveAndFlush(user);
        }

        String token = jwtUtils.generateToken(user.getUsername());

        return AuthResponse.builder()
                .token(token)
                .id(user.getId())
                .username(user.getUsername())
                .name(user.getName())
                .email(user.getEmail())
                .profilePic(user.getProfilePic())
                .build();
    }

    // -------------------------------------------------------------
    // CURRENT AUTHENTICATED USER
    // -------------------------------------------------------------

    public User getCurrentAuthenticatedUser() {

        Authentication auth =
                SecurityContextHolder.getContext().getAuthentication();

        if (auth != null &&
                auth.isAuthenticated() &&
                !"anonymousUser".equals(auth.getPrincipal())) {

            String username = auth.getName();

            Optional<User> userOpt =
                    userRepository.findByUsername(username);

            if (userOpt.isPresent()) {
                return userOpt.get();
            }
        }

        return null;
    }
}
