package com.evconnect.web;

import com.evconnect.model.User;
import com.evconnect.repo.UserRepo;
import com.evconnect.service.AuthService;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    record OtpRequest(String target) {}
    record Login(String target, String otp) {}
    record Register(String mobile, String email, String name, String role, String language,
                    String mobileOtp, String emailOtp) {}

    private final AuthService auth;
    private final UserRepo users;

    public AuthController(AuthService auth, UserRepo users) {
        this.auth = auth;
        this.users = users;
    }

    @PostMapping("/otp")
    public Map<String, Object> otp(@RequestBody OtpRequest r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sent", true);
        auth.sendOtp(r.target()).ifPresent(code -> m.put("demoOtp", code));
        return m;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Login r) {
        auth.verifyOtp(new AuthService.Proof(r.target(), r.otp()));
        User u = auth.findByTarget(r.target()).orElseThrow(() -> ApiException.bad("No account found. Please register"));
        return Map.of("token", auth.openSession(u.id));
    }

    /** Both the mobile number and the e-mail address are verified before the account is created. */
    @PostMapping("/register")
    public Map<String, Object> register(@RequestBody Register r) {
        String mobile = AuthService.normalize(r.mobile());
        String email = AuthService.normalize(r.email());
        if (mobile.contains("@") || !email.contains("@")) throw ApiException.bad("Enter both a mobile number and an e-mail");
        if (r.name() == null || r.name().isBlank() || r.name().length() > 80) throw ApiException.bad("Enter your name");
        if (users.findByMobile(mobile).isPresent() || users.findByEmail(email).isPresent()) {
            throw ApiException.conflict("An account with this mobile or e-mail already exists");
        }
        auth.verifyOtp(new AuthService.Proof(mobile, r.mobileOtp()), new AuthService.Proof(email, r.emailOtp()));
        User u = new User();
        u.mobile = mobile;
        u.email = email;
        u.name = r.name().trim();
        u.role = User.Role.valueOf(r.role() == null ? "DRIVER" : r.role());
        u.language = r.language() == null ? "en" : r.language();
        users.save(u);
        return Map.of("token", auth.openSession(u.id));
    }

    @PostMapping("/logout")
    public void logout(@RequestHeader("Authorization") String header) {
        auth.closeSession(header.replaceFirst("^Bearer ", ""));
    }
}
