package com.example.Instagram.service;

import com.example.Instagram.config.JwtUtils;
import com.example.Instagram.dto.UserDTO;
import com.example.Instagram.model.Notification;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.NotificationRepository;
import com.example.Instagram.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final AuthService authService;
    private final JwtUtils jwtUtils;

    @Transactional(readOnly = true)
    public UserDTO getCurrentUserProfile() {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in");
        }
        User user = userRepository.findById(authUser.getId()).orElse(authUser);
        return mapToDTO(user, false, true);
    }

    @Transactional(readOnly = true)
    public UserDTO getUserByUsername(String username) {
        User target = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
        User authUser = authService.getCurrentAuthenticatedUser();
        User currentUser = (authUser != null) ? userRepository.findById(authUser.getId()).orElse(null) : null;
        boolean isFollowing = currentUser != null && target.getFollowers().contains(currentUser);
        return mapToDTO(target, isFollowing, false);
    }

    @Transactional
    public UserDTO updateProfile(UserDTO dto) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to update your profile");
        }
        User user = userRepository.findById(authUser.getId()).orElseThrow();

        boolean usernameChanged = false;
        if (dto.getUsername() != null && !dto.getUsername().isBlank()
                && !dto.getUsername().trim().equals(user.getUsername())) {
            String newUsername = dto.getUsername().trim();
            if (userRepository.findByUsername(newUsername).isPresent()) {
                throw new RuntimeException("Username already taken");
            }
            user.setUsername(newUsername);
            usernameChanged = true;
        }
        if (dto.getName() != null) user.setName(dto.getName());
        if (dto.getBio() != null) user.setBio(dto.getBio());
        if (dto.getWebsite() != null) user.setWebsite(dto.getWebsite());
        if (dto.getProfilePic() != null) {
            user.setProfilePic(dto.getProfilePic().trim().isEmpty() ? null : dto.getProfilePic().trim());
        }

        user = userRepository.saveAndFlush(user);
        UserDTO result = mapToDTO(user, false, true);
        if (usernameChanged) {
            result.setToken(jwtUtils.generateToken(user.getUsername()));
        }
        return result;
    }

    @Transactional
    public boolean toggleFollow(Long targetUserId) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to follow users");
        }
        User currentUser = userRepository.findById(authUser.getId()).orElseThrow();
        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new RuntimeException("Target user not found"));

        if (currentUser.getId().equals(targetUser.getId())) {
            throw new RuntimeException("Cannot follow yourself");
        }

        boolean willFollow = !targetUser.getFollowers().contains(currentUser);
        if (willFollow) {
            targetUser.getFollowers().add(currentUser);
            currentUser.getFollowing().add(targetUser);
            currentUser.setFollowingCount(currentUser.getFollowing().size());
            targetUser.setFollowersCount(targetUser.getFollowers().size());

            // Notification
            notificationRepository.save(Notification.builder()
                    .recipient(targetUser)
                    .actor(currentUser)
                    .type("FOLLOW")
                    .message("started following you.")
                    .build());
        } else {
            targetUser.getFollowers().remove(currentUser);
            currentUser.getFollowing().remove(targetUser);
            currentUser.setFollowingCount(Math.max(0, currentUser.getFollowing().size()));
            targetUser.setFollowersCount(Math.max(0, targetUser.getFollowers().size()));
        }

        userRepository.save(targetUser);
        userRepository.save(currentUser);
        return willFollow;
    }

    @Transactional(readOnly = true)
    public List<UserDTO> getFollowers() {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) return List.of();
        User currentUser = userRepository.findById(authUser.getId()).orElse(null);
        if (currentUser == null) return List.of();

        return currentUser.getFollowers().stream()
                .map(u -> mapToDTO(u, true, false))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserDTO> getFollowing() {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) return List.of();
        User currentUser = userRepository.findById(authUser.getId()).orElse(null);
        if (currentUser == null) return List.of();

        return currentUser.getFollowing().stream()
                .map(u -> mapToDTO(u, true, false))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserDTO> getFollowingByUsername(String username) {
        User target = userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("User not found: " + username));
        User authUser = authService.getCurrentAuthenticatedUser();
        Set<Long> followingIds = getFollowingIds(authUser != null ? authUser.getId() : null);

        return target.getFollowing().stream()
                .map(u -> mapToDTO(u, followingIds.contains(u.getId()), false))
                .collect(Collectors.toList());
    }

    @Transactional
    public void removeFollower(Long followerId) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) throw new RuntimeException("Unauthorized");
        User currentUser = userRepository.findById(authUser.getId()).orElseThrow();
        User follower = userRepository.findById(followerId)
                .orElseThrow(() -> new RuntimeException("Follower not found"));

        currentUser.getFollowers().remove(follower);
        follower.getFollowing().remove(currentUser);
        currentUser.setFollowersCount(Math.max(0, currentUser.getFollowers().size()));
        follower.setFollowingCount(Math.max(0, follower.getFollowing().size()));

        userRepository.save(currentUser);
        userRepository.save(follower);
    }

    @Transactional(readOnly = true)
    public List<UserDTO> getSuggestions() {
        User authUser = authService.getCurrentAuthenticatedUser();
        Long currentUserId = authUser != null ? authUser.getId() : null;
        Set<Long> followingIds = getFollowingIds(currentUserId);
        List<User> candidates = userRepository.findSuggestedUsers(currentUserId, PageRequest.of(0, 3));
        if (candidates == null || candidates.isEmpty()) {
            return List.of();
        }

        return candidates.stream()
                .map(u -> {
                    UserDTO dto = mapToDTO(u, followingIds.contains(u.getId()), false);
                    dto.setSubtitle("Followed by sarah_wilson + 2 more");
                    return dto;
                })
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<UserDTO> searchUsers(String query) {
        if (query == null || query.isBlank()) return List.of();
        return userRepository.findByUsernameContainingIgnoreCaseOrNameContainingIgnoreCase(query, query)
                .stream()
                .map(u -> mapToDTO(u, false, false))
                .collect(Collectors.toList());
    }

    private Set<Long> getFollowingIds(Long userId) {
        if (userId == null) {
            return Collections.emptySet();
        }
        Set<Long> ids = userRepository.findFollowingUserIds(userId);
        return ids != null ? ids : Collections.emptySet();
    }

    private UserDTO mapToDTO(User user, boolean isFollowing, boolean includeEmail) {
        return UserDTO.builder()
                .id(String.valueOf(user.getId()))
                .username(user.getUsername())
                .name(user.getName())
                .email(includeEmail ? user.getEmail() : null)
                .profilePic(user.getProfilePic())
                .bio(user.getBio())
                .website(user.getWebsite())
                .postsCount(user.getPostsCount() != null ? user.getPostsCount() : 0)
                .followersCount(user.getFollowersCount() != null ? user.getFollowersCount() : 0)
                .followingCount(user.getFollowingCount() != null ? user.getFollowingCount() : 0)
                .isFollowing(isFollowing)
                .build();
    }
}
