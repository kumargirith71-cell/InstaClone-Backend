package com.example.Instagram.controller;

import com.example.Instagram.dto.UserDTO;
import com.example.Instagram.service.CloudinaryService;
import com.example.Instagram.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final CloudinaryService cloudinaryService;

    // Profile endpoints (matches frontend /api/profile)
    @GetMapping("/profile")
    public ResponseEntity<UserDTO> getProfile() {
        return ResponseEntity.ok(userService.getCurrentUserProfile());
    }

    @PutMapping("/profile")
    public ResponseEntity<UserDTO> updateProfile(@RequestBody UserDTO dto) {
        return ResponseEntity.ok(userService.updateProfile(dto));
    }

    // Followers & Following endpoints
    @GetMapping("/followers")
    public ResponseEntity<List<UserDTO>> getFollowers() {
        return ResponseEntity.ok(userService.getFollowers());
    }

    @GetMapping("/following")
    public ResponseEntity<List<UserDTO>> getFollowing() {
        return ResponseEntity.ok(userService.getFollowing());
    }

    @GetMapping("/users/{username}/following")
    public ResponseEntity<List<UserDTO>> getUserFollowing(@PathVariable String username) {
        return ResponseEntity.ok(userService.getFollowingByUsername(username));
    }

    @DeleteMapping("/followers/{id}")
    public ResponseEntity<Map<String, String>> removeFollower(@PathVariable Long id) {
        userService.removeFollower(id);
        return ResponseEntity.ok(Map.of("message", "Follower removed successfully"));
    }

    // Suggestions endpoint (matches frontend /api/suggestions)
    @GetMapping("/suggestions")
    public ResponseEntity<List<UserDTO>> getSuggestions() {
        return ResponseEntity.ok(userService.getSuggestions());
    }

    // User details and Follow/Unfollow
    @GetMapping("/users/{username}")
    public ResponseEntity<UserDTO> getUserByUsername(@PathVariable String username) {
        return ResponseEntity.ok(userService.getUserByUsername(username));
    }

    @PostMapping("/users/{id}/follow")
    public ResponseEntity<Map<String, Object>> toggleFollow(@PathVariable Long id) {
        boolean isFollowing = userService.toggleFollow(id);
        return ResponseEntity.ok(Map.of("following", isFollowing));
    }

    // Search users
    @GetMapping("/users/search")
    public ResponseEntity<List<UserDTO>> searchUsers(@RequestParam String q) {
        return ResponseEntity.ok(userService.searchUsers(q));
    }

    // Avatar upload via Cloudinary
    @PostMapping("/users/avatar")
    public ResponseEntity<Map<String, String>> uploadAvatar(@RequestParam("file") MultipartFile file) {
        CloudinaryService.validateAvatarFile(file);
        String url = cloudinaryService.uploadAvatar(file);
        return ResponseEntity.ok(Map.of("profilePic", url));
    }
}
