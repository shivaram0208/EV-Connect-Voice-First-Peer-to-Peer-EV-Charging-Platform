package com.evconnect.service;

import com.evconnect.model.AuthSession;
import com.evconnect.model.OtpCode;
import com.evconnect.model.User;
import com.evconnect.repo.AuthSessionRepo;
import com.evconnect.repo.OtpCodeRepo;
import com.evconnect.repo.UserRepo;
import com.evconnect.web.ApiException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final SecureRandom random = new SecureRandom();
    private final UserRepo users;
    private final OtpCodeRepo otps;
    private final AuthSessionRepo sessions;
    private final boolean demoMode;

    public AuthService(UserRepo users, OtpCodeRepo otps, AuthSessionRepo sessions,
                       @Value("${app.demo-mode:false}") boolean demoMode) {
        this.users = users;
        this.otps = otps;
        this.sessions = sessions;
        this.demoMode = demoMode;
    }

    public static String normalize(String target) {
        String t = target == null ? "" : target.trim().toLowerCase(Locale.ROOT);
        if (t.contains("@")) {
            if (!t.matches("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+")) throw ApiException.bad("Enter a valid e-mail address");
            return t;
        }
        String digits = t.replaceAll("[\\s-]", "").replaceFirst("^\\+91", "");
        if (!digits.matches("[6-9]\\d{9}")) throw ApiException.bad("Enter a valid 10-digit Indian mobile number");
        return digits;
    }

    /** Creates a 6-digit OTP. Returns it only in demo mode, since no SMS or e-mail gateway is connected. */
    @Transactional
    public Optional<String> sendOtp(String rawTarget) {
        String target = normalize(rawTarget);
        Instant now = Instant.now();
        otps.findFirstByTargetOrderByIdDesc(target).ifPresent(last -> {
            if (Duration.between(last.createdAt, now).toSeconds() < 20) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Please wait 20 seconds before asking for another OTP");
            }
        });
        String code = String.format("%06d", random.nextInt(1_000_000));
        otps.deleteByTarget(target);
        OtpCode o = new OtpCode();
        o.target = target;
        o.otpHash = sha256(target + ":" + code);
        o.createdAt = now;
        o.expiresAt = now.plus(Duration.ofMinutes(5));
        otps.save(o);
        if (demoMode) {
            log.info("DEMO OTP for {} is {}", target, code);
            return Optional.of(code);
        }
        // Production: call an SMS / e-mail provider here.
        return Optional.empty();
    }

    public record Proof(String target, String code) {}

    // noRollbackFor keeps the failed-attempt counter even though an error is returned.
    @Transactional(noRollbackFor = ApiException.class)
    public void verifyOtp(Proof... proofs) {
        // Check every code before consuming any, so one typo does not waste the others.
        List<OtpCode> matched = new ArrayList<>();
        for (Proof p : proofs) matched.add(check(p));
        otps.deleteAll(matched);
    }

    private OtpCode check(Proof p) {
        String target = normalize(p.target());
        OtpCode o = otps.findFirstByTargetOrderByIdDesc(target)
                .orElseThrow(() -> ApiException.bad("Request an OTP first"));
        if (Instant.now().isAfter(o.expiresAt) || o.attempts >= 5) {
            throw ApiException.bad("OTP expired. Request a new one");
        }
        if (p.code() == null || !MessageDigest.isEqual(sha256(target + ":" + p.code().trim()).getBytes(StandardCharsets.UTF_8),
                o.otpHash.getBytes(StandardCharsets.UTF_8))) {
            o.attempts++;
            otps.save(o);
            throw ApiException.bad("Wrong OTP for " + target);
        }
        return o;
    }

    public Optional<User> findByTarget(String rawTarget) {
        String t = normalize(rawTarget);
        return t.contains("@") ? users.findByEmail(t) : users.findByMobile(t);
    }

    public String openSession(Long userId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        AuthSession s = new AuthSession();
        s.tokenHash = sha256(token);
        s.userId = userId;
        s.expiresAt = Instant.now().plus(Duration.ofDays(7));
        sessions.save(s);
        return token;
    }

    public Long userIdFor(String header) {
        if (header != null && header.startsWith("Bearer ")) {
            Optional<AuthSession> s = sessions.findByTokenHash(sha256(header.substring(7)));
            if (s.isPresent() && s.get().expiresAt.isAfter(Instant.now())) return s.get().userId;
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "Please sign in");
    }

    public void closeSession(String token) {
        sessions.findByTokenHash(sha256(token)).ifPresent(sessions::delete);
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
