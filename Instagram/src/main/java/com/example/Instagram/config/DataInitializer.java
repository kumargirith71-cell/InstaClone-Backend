package com.example.Instagram.config;

import com.example.Instagram.model.Comment;
import com.example.Instagram.model.Notification;
import com.example.Instagram.model.Post;
import com.example.Instagram.model.Story;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.CommentRepository;
import com.example.Instagram.repository.NotificationRepository;
import com.example.Instagram.repository.PostRepository;
import com.example.Instagram.repository.StoryRepository;
import com.example.Instagram.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import java.util.List;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final StoryRepository storyRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        if (jdbcTemplate != null) {
            try {
                jdbcTemplate.execute("ALTER TABLE users MODIFY COLUMN profile_pic LONGTEXT");
            } catch (Exception ignored) {
            }
        }

        if (userRepository.count() > 0) {
            return; // Data already exists
        }

        System.out.println(">>> Initializing sample Instagram database records in MySQL...");

        // 1. Create Users
        User giri = User.builder()
                .username("giri")
                .name("Giri Prasath")
                .email("giri@example.com")
                .password(passwordEncoder.encode("Girith007@"))
                .profilePic("/images/150.jpg")
                .bio("Senior Frontend Engineer & UI/UX Craftsman ✨\nBuilding modern web experiences • React & Spring Boot\n📍 Chennai, India")
                .website("https://github.com/giri")
                .postsCount(5)
                .followersCount(1420)
                .followingCount(384)
                .build();

        User john = User.builder()
                .username("john_doe")
                .name("John Doe")
                .email("john@example.com")
                .password(passwordEncoder.encode("password123"))
                .profilePic("/images/150.jpg")
                .bio("Travel enthusiast & nomad 🌍✈️")
                .postsCount(1)
                .followersCount(840)
                .followingCount(210)
                .build();

        User sarah = User.builder()
                .username("sarah_wilson")
                .name("Sarah Wilson")
                .email("sarah@example.com")
                .password(passwordEncoder.encode("password123"))
                .profilePic("/images/151.jpg")
                .bio("Fitness trainer • Hard work pays off 💪🔥")
                .postsCount(1)
                .followersCount(2450)
                .followingCount(450)
                .build();

        User foodie = User.builder()
                .username("foodie_diaries")
                .name("Foodie Diaries")
                .email("foodie@example.com")
                .password(passwordEncoder.encode("password123"))
                .profilePic("/images/152.jpg")
                .bio("Good food, good mood! 🍕❤️")
                .postsCount(1)
                .followersCount(1120)
                .followingCount(300)
                .build();

        User alex = User.builder()
                .username("alex_photography")
                .name("Alex Rostova")
                .email("alex@example.com")
                .password(passwordEncoder.encode("password123"))
                .profilePic("/images/153.jpg")
                .bio("Landscape & Wildlife Photographer 🌅")
                .postsCount(1)
                .followersCount(5600)
                .followingCount(340)
                .build();

        User mike = User.builder()
                .username("tech_with_mike")
                .name("Mike Developer")
                .email("mike@example.com")
                .password(passwordEncoder.encode("password123"))
                .profilePic("/images/153.jpg")
                .bio("Building software 💻🚀")
                .postsCount(1)
                .followersCount(1800)
                .followingCount(290)
                .build();

        userRepository.saveAll(List.of(giri, john, sarah, foodie, alex, mike));

        // Follow relationships
        giri.getFollowers().add(john);
        giri.getFollowers().add(sarah);
        giri.getFollowers().add(foodie);
        userRepository.save(giri);

        // 2. Create Sample Posts
        Post post1 = Post.builder()
                .user(john)
                .image("/images/photo-1500530855697-b586d89ba3ee.jpg")
                .caption("Exploring new places and creating unforgettable memories! 🌍✈️ The serenity of the high hills never fails to amaze.")
                .location("Manali, Himachal Pradesh")
                .likes(1245)
                .comments(2)
                .hashtags(List.of("travel", "mountains", "explore", "wanderlust"))
                .createdAt(LocalDateTime.now().minusHours(2))
                .build();

        Post post2 = Post.builder()
                .user(sarah)
                .image("/images/photo-1534438327276-14e5300c3a48.jpg")
                .caption("No excuses. Just pure consistency, patience, and hard work. 💪🔥 Every rep brings you one step closer to your best self.")
                .location("Gold's Gym Downtown")
                .likes(2456)
                .comments(2)
                .hashtags(List.of("fitness", "gym", "workout", "motivation"))
                .createdAt(LocalDateTime.now().minusHours(4))
                .build();

        Post post3 = Post.builder()
                .user(foodie)
                .image("/images/photo-1565299624946-b28f40a0ae38 copy 2.jpg")
                .caption("Good food, good mood! 🍕❤️ Handcrafted wood-fired pizza with fresh basil and buffalo mozzarella. Who wants a slice?")
                .location("Toscano Trattoria, Chennai")
                .likes(892)
                .comments(1)
                .hashtags(List.of("foodie", "pizza", "italianfood", "foodlover"))
                .createdAt(LocalDateTime.now().minusHours(6))
                .build();

        Post post4 = Post.builder()
                .user(alex)
                .image("/images/photo-1470770841072-f978cf4d019e.jpg")
                .caption("Sometimes all you need is a little peace and a golden sunset. 🌅 Captured during golden hour amidst the alpine meadows.")
                .location("Lauterbrunnen, Switzerland")
                .likes(5678)
                .comments(2)
                .hashtags(List.of("nature", "sunset", "switzerland", "photography"))
                .createdAt(LocalDateTime.now().minusHours(8))
                .build();

        Post post5 = Post.builder()
                .user(mike)
                .image("/images/photo-1534438327276-14e5300c3a48.jpg")
                .caption("Building something amazing, one line of code at a time. 💻🚀 What projects are you working on this weekend?")
                .location("Bangalore Tech Park")
                .likes(1567)
                .comments(1)
                .hashtags(List.of("coding", "developer", "technology", "setup"))
                .createdAt(LocalDateTime.now().minusHours(10))
                .build();

        postRepository.saveAll(List.of(post1, post2, post3, post4, post5));

        // 3. Comments
        commentRepository.save(Comment.builder()
                .post(post1)
                .user(alex)
                .text("Incredible shot! What camera did you use?")
                .createdAt(LocalDateTime.now().minusHours(1))
                .build());

        commentRepository.save(Comment.builder()
                .post(post1)
                .user(sarah)
                .text("Adding this to my bucket list right now! 😍")
                .createdAt(LocalDateTime.now().minusMinutes(45))
                .build());

        commentRepository.save(Comment.builder()
                .post(post2)
                .user(mike)
                .text("Beast mode on! 🔥")
                .createdAt(LocalDateTime.now().minusHours(3))
                .build());

        // 4. Stories
        LocalDateTime now = LocalDateTime.now();
        storyRepository.save(Story.builder().user(john).image("/images/photo-1500530855697-b586d89ba3ee.jpg").createdAt(now.minusHours(2)).expiresAt(now.plusHours(22)).build());
        storyRepository.save(Story.builder().user(sarah).image("/images/photo-1534438327276-14e5300c3a48.jpg").createdAt(now.minusHours(4)).expiresAt(now.plusHours(20)).build());
        storyRepository.save(Story.builder().user(foodie).image("/images/photo-1565299624946-b28f40a0ae38 copy 2.jpg").createdAt(now.minusHours(6)).expiresAt(now.plusHours(18)).build());
        storyRepository.save(Story.builder().user(alex).image("/images/photo-1470770841072-f978cf4d019e.jpg").createdAt(now.minusHours(7)).expiresAt(now.plusHours(17)).build());
        storyRepository.save(Story.builder().user(mike).image("/images/photo-1534438327276-14e5300c3a48.jpg").createdAt(now.minusHours(9)).expiresAt(now.plusHours(15)).build());

        // 5. Initial Notifications
        notificationRepository.save(Notification.builder()
                .recipient(giri)
                .actor(sarah)
                .type("LIKE")
                .message("liked your photo.")
                .targetImage("/images/photo-1500530855697-b586d89ba3ee.jpg")
                .createdAt(LocalDateTime.now().minusHours(2))
                .build());

        notificationRepository.save(Notification.builder()
                .recipient(giri)
                .actor(alex)
                .type("FOLLOW")
                .message("started following you.")
                .createdAt(LocalDateTime.now().minusHours(4))
                .build());

        System.out.println(">>> Sample Instagram records successfully created in MySQL!");
    }
}
