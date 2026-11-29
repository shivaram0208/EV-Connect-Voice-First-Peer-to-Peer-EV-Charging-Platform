package com.evconnect.web;

import com.evconnect.model.User;
import com.evconnect.repo.UserRepo;
import com.evconnect.service.FileStorage;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/me")
public class ProfileController {
    record Update(String name, String role, String language, String vehicleModel, Double batteryKwh,
                  Double vehicleMaxKw, String vehicleConnector) {}

    private final UserRepo users;
    private final FileStorage files;

    public ProfileController(UserRepo users, FileStorage files) {
        this.users = users;
        this.files = files;
    }

    @GetMapping
    public User me(@RequestAttribute Long userId) {
        return users.findById(userId).orElseThrow(() -> ApiException.notFound("User"));
    }

    @PutMapping
    public User update(@RequestAttribute Long userId, @RequestBody Update r) {
        User u = me(userId);
        if (r.name() != null && !r.name().isBlank()) u.name = r.name().trim();
        if (r.role() != null) u.role = User.Role.valueOf(r.role());
        if (r.language() != null) u.language = r.language();
        if (r.vehicleModel() != null) u.vehicleModel = r.vehicleModel();
        if (r.vehicleConnector() != null) u.vehicleConnector = r.vehicleConnector();
        if (r.batteryKwh() != null) u.batteryKwh = range(r.batteryKwh(), 0.5, 500);
        if (r.vehicleMaxKw() != null) u.vehicleMaxKw = range(r.vehicleMaxKw(), 0, 500);
        return users.save(u);
    }

    @PostMapping("/photo")
    public User photo(@RequestAttribute Long userId, @RequestParam("file") MultipartFile file) {
        User u = me(userId);
        u.photoUrl = files.saveImage(file);
        return users.save(u);
    }

    private static double range(double v, double min, double max) {
        if (!(v >= min && v <= max)) throw ApiException.bad("Value out of range");
        return v;
    }
}
