package com.example.Instagram.controller;

import com.example.Instagram.dto.*;
import com.example.Instagram.service.AuthService;
import com.example.Instagram.service.CloudinaryService;
import com.example.Instagram.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final CloudinaryService cloudinaryService;

    // --- Registration Endpoints ---
    @PostMapping("/avatar")
    public ResponseEntity<Map<String, String>> uploadRegistrationAvatar(@RequestParam("file") MultipartFile file) {
        CloudinaryService.validateAvatarFile(file);
        String url = cloudinaryService.uploadAvatar(file);
        return ResponseEntity.ok(Map.of("profilePic", url));
    }
    @PostMapping("/register/send-otp")
    public ResponseEntity<OtpResponse> sendRegistrationOtp(@RequestBody RegisterRequest request) {
        return ResponseEntity.ok(authService.sendRegistrationOtp(request));
    }

    @PostMapping("/register/verify-otp")
    public ResponseEntity<AuthResponse> verifyRegistrationOtp(@RequestBody VerifyOtpRequest request) {
        return ResponseEntity.ok(authService.verifyRegistrationOtp(request));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request) {
        return ResponseEntity.ok(authService.register(request));
    }

    // --- Forgot Password Endpoints ---
    @PostMapping("/forgot-password/send-otp")
    public ResponseEntity<OtpResponse> sendForgotPasswordOtp(@RequestBody ForgotPasswordRequest request) {
        return ResponseEntity.ok(authService.sendForgotPasswordOtp(request));
    }

    @PostMapping("/forgot-password/reset")
    public ResponseEntity<Map<String, Object>> resetPassword(@RequestBody ResetPasswordRequest request) {
        return ResponseEntity.ok(authService.resetPassword(request));
    }

    // --- Login ---
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@RequestBody AuthRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<UserDTO> getCurrentUser() {
        return ResponseEntity.ok(userService.getCurrentUserProfile());
    }
}
