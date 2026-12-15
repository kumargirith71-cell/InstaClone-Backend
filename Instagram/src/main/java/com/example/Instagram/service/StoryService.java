package com.example.Instagram.service;

import com.example.Instagram.dto.StoryDTO;
import com.example.Instagram.model.Story;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.StoryRepository;
import com.example.Instagram.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StoryService {

    private final StoryRepository storyRepository;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final CloudinaryService cloudinaryService;

    @Transactional(readOnly = true)
    public List<StoryDTO> getActiveStories() {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in");
        }
        User currentUser = userRepository.findById(authUser.getId()).orElse(authUser);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime cutoff24h = now.minusHours(24);

        Set<Long> allowedUserIds = new HashSet<>();
        allowedUserIds.add(currentUser.getId());
        if (currentUser.getFollowing() != null) {
            currentUser.getFollowing().forEach(u -> allowedUserIds.add(u.getId()));
        }

        return storyRepository.findByExpiresAtAfterOrderByCreatedAtDesc(now)
                .stream()
                .filter(story -> story.getCreatedAt() == null || story.getCreatedAt().isAfter(cutoff24h))
                .filter(story -> story.getUser() != null && allowedUserIds.contains(story.getUser().getId()))
                .map(story -> {
                    boolean isViewed = story.getViewers() != null
                            && story.getViewers().stream().anyMatch(u -> u.getId().equals(currentUser.getId()));
                    return StoryDTO.builder()
                            .id(String.valueOf(story.getId()))
                            .username(story.getUser().getUsername())
                            .profilePic(story.getUser().getProfilePic())
                            .image(story.getImage())
                            .time(formatTimeAgo(story.getCreatedAt()))
                            .isViewed(isViewed)
                            .build();
                })
                .collect(Collectors.toList());
    }

    @Transactional
    public StoryDTO createStory(StoryDTO dto, MultipartFile file) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to create a story");
        }
        User currentUser = userRepository.findById(authUser.getId()).orElseThrow();

        String imageUrl = dto.getImage();
        if (file != null && !file.isEmpty()) {
            imageUrl = cloudinaryService.uploadFile(file);
        }

        if (imageUrl == null || imageUrl.isBlank()) {
            imageUrl = "/images/photo-1500530855697-b586d89ba3ee.jpg";
        }

        LocalDateTime now = LocalDateTime.now();
        Story story = Story.builder()
                .user(currentUser)
                .image(imageUrl)
                .createdAt(now)
                .expiresAt(now.plusHours(24))
                .build();

        story = storyRepository.save(story);

        return StoryDTO.builder()
                .id(String.valueOf(story.getId()))
                .username(currentUser.getUsername())
                .profilePic(currentUser.getProfilePic())
                .image(story.getImage())
                .time("Just now")
                .isViewed(false)
                .build();
    }

    @Transactional
    public void markStoryViewed(Long storyId) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) return;
        User currentUser = userRepository.findById(authUser.getId()).orElse(null);
        if (currentUser == null) return;

        Story story = storyRepository.findById(storyId)
                .orElseThrow(() -> new RuntimeException("Story not found: " + storyId));

        story.getViewers().add(currentUser);
        storyRepository.save(story);
    }

    private String formatTimeAgo(LocalDateTime time) {
        if (time == null) return "2h";
        Duration duration = Duration.between(time, LocalDateTime.now());
        long hours = duration.getSeconds() / 3600;
        if (hours < 1) return (duration.getSeconds() / 60) + "m";
        return hours + "h";
    }
}
