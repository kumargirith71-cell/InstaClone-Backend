package com.example.Instagram.service;

import com.example.Instagram.dto.RegisterRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.core.JacksonException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
@Slf4j
public class OtpRedisService {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    // ---------------- CONFIGURATION ----------------

    private static final long OTP_EXPIRY = 300;               // 5 minutes
    private static final long REGISTRATION_DATA_EXPIRY = 600; // 10 minutes
    private static final long COUNTER_WINDOW = 1200;         // 20 minutes
    private static final long LOCKOUT_DURATION = 1200;       // 20 minutes
    private static final long RESEND_COOLDOWN = 30;          // 30 seconds

    private static final int MAX_INVALID_ATTEMPTS = 3;
    private static final int MAX_RESENDS = 3;

    // In-memory fallback if Redis connection fails or is unavailable
    private final Map<String, MemoryEntry> inMemoryStore = new ConcurrentHashMap<>();

    private static class MemoryEntry {
        final String value;
        final Instant expireAt;

        MemoryEntry(String value, long ttlSeconds) {
            this.value = value;
            this.expireAt = Instant.now().plusSeconds(ttlSeconds);
        }

        boolean isExpired() {
            return Instant.now().isAfter(expireAt);
        }
    }

    private boolean inMemoryHasKey(String key) {
        MemoryEntry entry = inMemoryStore.get(key);
        if (entry != null) {
            if (entry.isExpired()) {
                inMemoryStore.remove(key);
                return false;
            }
            return true;
        }
        return false;
    }

    private long getInMemoryExpireSeconds(String key) {
        MemoryEntry entry = inMemoryStore.get(key);
        if (entry != null) {
            if (entry.isExpired()) {
                inMemoryStore.remove(key);
                return 0;
            }
            long diff = entry.expireAt.getEpochSecond() - Instant.now().getEpochSecond();
            return Math.max(1, diff);
        }
        return 0;
    }

    // ---------------- ATOMIC RESEND SCRIPT ----------------

    /*
     * Returns:
     *  1, 2, 3 = Resend allowed
     * -1       = Cooldown active
     * -2       = Maximum resend limit reached
     */
    private static final DefaultRedisScript<Long> RESEND_SCRIPT =
            new DefaultRedisScript<>(
                    "if redis.call('EXISTS', KEYS[2]) == 1 then " +
                            "return -1 " +
                            "end " +

                            "local count = tonumber(redis.call('GET', KEYS[1]) or '0') " +

                            "if count >= tonumber(ARGV[3]) then " +
                            "return -2 " +
                            "end " +

                            "count = redis.call('INCR', KEYS[1]) " +

                            "if count == 1 then " +
                            "redis.call('EXPIRE', KEYS[1], ARGV[1]) " +
                            "end " +

                            "redis.call('SET', KEYS[2], 'ACTIVE', 'EX', ARGV[2]) " +

                            "return count",
                    Long.class
            );

    // ---------------- ATOMIC INVALID ATTEMPT SCRIPT ----------------

    /*
     * Increments invalid attempts atomically.
     * On third incorrect attempt, creates 20-minute lockout.
     */
    private static final DefaultRedisScript<Long> INVALID_ATTEMPT_SCRIPT =
            new DefaultRedisScript<>(
                    "if redis.call('EXISTS', KEYS[2]) == 1 then " +
                            "return -1 " +
                            "end " +

                            "local attempts = redis.call('INCR', KEYS[1]) " +

                            "if attempts == 1 then " +
                            "redis.call('EXPIRE', KEYS[1], ARGV[1]) " +
                            "end " +

                            "if attempts >= tonumber(ARGV[2]) then " +
                            "redis.call('SET', KEYS[2], 'LOCKED', 'EX', ARGV[3]) " +
                            "return -2 " +
                            "end " +

                            "return attempts",
                    Long.class
            );

    // ---------------- EMAIL NORMALIZATION ----------------

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Email cannot be empty");
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    // ---------------- REDIS KEY GENERATION ----------------

    private String otpKey(String prefix, String email) {
        return "otp:" + prefix + ":" + normalizeEmail(email);
    }

    private String cooldownKey(String prefix, String email) {
        return "otp:" + prefix + ":cooldown:" + normalizeEmail(email);
    }

    private String resendCountKey(String prefix, String email) {
        return "otp:" + prefix + ":resend_count:" + normalizeEmail(email);
    }

    private String attemptsKey(String prefix, String email) {
        return "otp:" + prefix + ":attempts:" + normalizeEmail(email);
    }

    private String lockoutKey(String prefix, String email) {
        return "otp:" + prefix + ":lockout:" + normalizeEmail(email);
    }

    private String registrationDataKey(String email) {
        return "reg:data:" + normalizeEmail(email);
    }

    // ---------------- CORE REDIS OPERATIONS ----------------

    private void set(String key, String value, long ttlSeconds) {
        try {
            redisTemplate.opsForValue().set(
                    key,
                    value,
                    Duration.ofSeconds(ttlSeconds)
            );
        } catch (Exception ex) {
            log.warn("Redis set failed for {}: {}, using fallback", key, ex.getMessage());
            inMemoryStore.put(key, new MemoryEntry(value, ttlSeconds));
        }
    }

    private String get(String key) {
        try {
            String val = redisTemplate.opsForValue().get(key);
            if (val != null) return val;
        } catch (Exception ex) {
            log.warn("Redis get failed for {}: {}, checking fallback", key, ex.getMessage());
        }
        MemoryEntry entry = inMemoryStore.get(key);
        if (entry != null) {
            if (entry.isExpired()) {
                inMemoryStore.remove(key);
                return null;
            }
            return entry.value;
        }
        return null;
    }

    private void delete(String key) {
        try {
            redisTemplate.delete(key);
        } catch (Exception ignored) {
        }
        inMemoryStore.remove(key);
    }

    private long getExpireSeconds(String key) {
        try {
            Long seconds = redisTemplate.getExpire(key, TimeUnit.SECONDS);
            return seconds != null && seconds > 0 ? seconds : 0;
        } catch (Exception ex) {
            return getInMemoryExpireSeconds(key);
        }
    }

    // ---------------- LOCKOUT MANAGEMENT ----------------

    public boolean isLockedOut(String prefix, String email) {
        String key = lockoutKey(prefix, email);
        try {
            return Boolean.TRUE.equals(
                    redisTemplate.hasKey(key)
            );
        } catch (Exception ex) {
            log.warn("Redis isLockedOut check failed, checking fallback: {}", ex.getMessage());
            return inMemoryHasKey(key);
        }
    }

    public long getRemainingLockoutSeconds(String prefix, String email) {
        return getExpireSeconds(lockoutKey(prefix, email));
    }

    public long getRemainingLockoutMinutes(String prefix, String email) {
        long seconds = getRemainingLockoutSeconds(prefix, email);
        return (seconds + 59) / 60;
    }

    public void setLockout(String prefix, String email) {
        set(lockoutKey(prefix, email), "LOCKED", LOCKOUT_DURATION);
        log.warn("OTP lockout activated for {}", normalizeEmail(email));
    }

    // ---------------- COOLDOWN MANAGEMENT ----------------

    public boolean isCooldownActive(String prefix, String email) {
        String key = cooldownKey(prefix, email);
        try {
            return Boolean.TRUE.equals(
                    redisTemplate.hasKey(key)
            );
        } catch (Exception ex) {
            return inMemoryHasKey(key);
        }
    }

    public long getRemainingCooldownSeconds(String prefix, String email) {
        return getExpireSeconds(cooldownKey(prefix, email));
    }

    public void setCooldown(String prefix, String email) {
        set(cooldownKey(prefix, email), "ACTIVE", RESEND_COOLDOWN);
    }

    // ---------------- RESEND MANAGEMENT ----------------

    public long getResendCount(String prefix, String email) {
        String value = get(resendCountKey(prefix, email));
        return value != null ? Long.parseLong(value) : 0;
    }

    public long incrementResendCount(String prefix, String email) {
        String key = resendCountKey(prefix, email);
        try {
            Long count = redisTemplate.execute(
                    new DefaultRedisScript<>(
                            "local count = redis.call('INCR', KEYS[1]) " +
                                    "if count == 1 then " +
                                    "redis.call('EXPIRE', KEYS[1], ARGV[1]) " +
                                    "end " +
                                    "return count",
                            Long.class
                    ),
                    List.of(key),
                    String.valueOf(COUNTER_WINDOW)
            );

            if (count != null) return count;
        } catch (Exception ex) {
            log.warn("Redis incrementResendCount failed, using fallback: {}", ex.getMessage());
        }

        MemoryEntry entry = inMemoryStore.get(key);
        long count = entry != null ? Long.parseLong(entry.value) + 1 : 1;
        inMemoryStore.put(key, new MemoryEntry(String.valueOf(count), COUNTER_WINDOW));
        return count;
    }

    public boolean canResendOtp(String prefix, String email) {
        return getResendCount(prefix, email) < MAX_RESENDS;
    }

    public long tryAcquireResend(String prefix, String email) {
        try {
            Long result = redisTemplate.execute(
                    RESEND_SCRIPT,
                    List.of(
                            resendCountKey(prefix, email),
                            cooldownKey(prefix, email)
                    ),
                    String.valueOf(COUNTER_WINDOW),
                    String.valueOf(RESEND_COOLDOWN),
                    String.valueOf(MAX_RESENDS)
            );

            if (result != null) {
                return result;
            }
        } catch (Exception ex) {
            log.warn("Redis tryAcquireResend failed, executing in-memory fallback: {}", ex.getMessage());
            return fallbackAcquireResend(prefix, email);
        }

        return fallbackAcquireResend(prefix, email);
    }

    private synchronized long fallbackAcquireResend(String prefix, String email) {
        String coolKey = cooldownKey(prefix, email);
        if (inMemoryHasKey(coolKey)) {
            return -1; // Cooldown active
        }
        String countKey = resendCountKey(prefix, email);
        MemoryEntry entry = inMemoryStore.get(countKey);
        long count = entry != null ? Long.parseLong(entry.value) : 0;
        if (count >= MAX_RESENDS) {
            return -2; // Max resend limit reached
        }
        count++;
        inMemoryStore.put(countKey, new MemoryEntry(String.valueOf(count), COUNTER_WINDOW));
        inMemoryStore.put(coolKey, new MemoryEntry("ACTIVE", RESEND_COOLDOWN));
        return count;
    }

    // ---------------- INVALID ATTEMPT MANAGEMENT ----------------

    public long getInvalidAttempts(String prefix, String email) {
        String value = get(attemptsKey(prefix, email));
        return value != null ? Long.parseLong(value) : 0;
    }

    public long incrementInvalidAttempts(String prefix, String email) {
        try {
            Long result = redisTemplate.execute(
                    INVALID_ATTEMPT_SCRIPT,
                    List.of(
                            attemptsKey(prefix, email),
                            lockoutKey(prefix, email)
                    ),
                    String.valueOf(COUNTER_WINDOW),
                    String.valueOf(MAX_INVALID_ATTEMPTS),
                    String.valueOf(LOCKOUT_DURATION)
            );

            if (result != null) {
                return result;
            }
        } catch (Exception ex) {
            log.warn("Redis incrementInvalidAttempts failed, executing in-memory fallback: {}", ex.getMessage());
            return fallbackIncrementInvalidAttempts(prefix, email);
        }

        return fallbackIncrementInvalidAttempts(prefix, email);
    }

    private synchronized long fallbackIncrementInvalidAttempts(String prefix, String email) {
        String lockKey = lockoutKey(prefix, email);
        if (inMemoryHasKey(lockKey)) {
            return -1; // Already locked
        }
        String attKey = attemptsKey(prefix, email);
        MemoryEntry entry = inMemoryStore.get(attKey);
        long attempts = entry != null ? Long.parseLong(entry.value) : 0;
        attempts++;
        if (attempts >= MAX_INVALID_ATTEMPTS) {
            inMemoryStore.put(lockKey, new MemoryEntry("LOCKED", LOCKOUT_DURATION));
            inMemoryStore.remove(attKey);
            return -2; // Lockout activated
        }
        inMemoryStore.put(attKey, new MemoryEntry(String.valueOf(attempts), COUNTER_WINDOW));
        return attempts;
    }

    public boolean hasExceededMaxAttempts(String prefix, String email) {
        return isLockedOut(prefix, email)
                || getInvalidAttempts(prefix, email) >= MAX_INVALID_ATTEMPTS;
    }

    public void clearInvalidAttempts(String prefix, String email) {
        delete(attemptsKey(prefix, email));
    }

    // ---------------- REGISTRATION OTP ----------------

    public void saveRegistrationOtp(
            String email,
            String otp,
            RegisterRequest data) {

        String normalizedEmail = normalizeEmail(email);

        try {
            String json = objectMapper.writeValueAsString(data);

            set(
                    otpKey("reg", normalizedEmail),
                    otp,
                    OTP_EXPIRY
            );

            set(
                    registrationDataKey(normalizedEmail),
                    json,
                    REGISTRATION_DATA_EXPIRY
            );

            log.info("Registration OTP saved for {}", normalizedEmail);

        } catch (JacksonException ex) {
            throw new IllegalStateException(
                    "Unable to serialize registration data",
                    ex
            );
        }
    }

    public String getRegistrationOtp(String email) {
        return get(otpKey("reg", email));
    }

    public RegisterRequest getPendingRegistration(String email) {
        String json = get(registrationDataKey(email));

        if (json == null) {
            return null;
        }

        try {
            return objectMapper.readValue(
                    json,
                    RegisterRequest.class
            );

        } catch (JacksonException ex) {
            throw new IllegalStateException(
                    "Unable to deserialize registration data",
                    ex
            );
        }
    }

    public void clearRegistrationData(String email) {
        delete(otpKey("reg", email));
        delete(registrationDataKey(email));

        clearInvalidAttempts("reg", email);

        delete(cooldownKey("reg", email));
        delete(resendCountKey("reg", email));
        delete(lockoutKey("reg", email));

        log.info("Registration data cleared for {}", normalizeEmail(email));
    }

    // ---------------- FORGOT PASSWORD OTP ----------------

    public void saveForgotPasswordOtp(String email, String otp) {
        set(
                otpKey("forgot", email),
                otp,
                OTP_EXPIRY
        );

        log.info("Forgot password OTP saved for {}", normalizeEmail(email));
    }

    public String getForgotPasswordOtp(String email) {
        return get(otpKey("forgot", email));
    }

    public void clearForgotPassword(String email) {
        delete(otpKey("forgot", email));

        clearInvalidAttempts("forgot", email);

        delete(cooldownKey("forgot", email));
        delete(resendCountKey("forgot", email));
        delete(lockoutKey("forgot", email));

        log.info("Forgot password data cleared for {}", normalizeEmail(email));
    }

    // ---------------- CONFIGURATION GETTERS ----------------

    public long getOtpExpirySeconds() {
        return OTP_EXPIRY;
    }

    public long getResendCooldownSeconds() {
        return RESEND_COOLDOWN;
    }

    public long getLockoutDurationSeconds() {
        return LOCKOUT_DURATION;
    }

    public int getMaxResends() {
        return MAX_RESENDS;
    }

    public int getMaxInvalidAttempts() {
        return MAX_INVALID_ATTEMPTS;
    }
}
