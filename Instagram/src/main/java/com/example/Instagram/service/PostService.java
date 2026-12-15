package com.example.Instagram.service;

import com.example.Instagram.dto.CommentDTO;
import com.example.Instagram.dto.PostDTO;
import com.example.Instagram.model.Comment;
import com.example.Instagram.model.Notification;
import com.example.Instagram.model.Post;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.CommentRepository;
import com.example.Instagram.repository.NotificationRepository;
import com.example.Instagram.repository.PostRepository;
import com.example.Instagram.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PostService {

    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final AuthService authService;
    private final CloudinaryService cloudinaryService;

    @Transactional(readOnly = true)
    public List<PostDTO> getAllPosts() {
        User currentUser = authService.getCurrentAuthenticatedUser();
        List<Post> posts = postRepository.findAllByOrderByCreatedAtDesc();
        return mapToDTOs(posts, currentUser);
    }

    @Transactional(readOnly = true)
    public PostDTO getPostById(Long id) {
        User currentUser = authService.getCurrentAuthenticatedUser();
        Post post = postRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Post not found: " + id));
        return mapToDTOs(List.of(post), currentUser).get(0);
    }

    @Transactional(readOnly = true)
    public List<PostDTO> getPostsByUsername(String username) {
        User currentUser = authService.getCurrentAuthenticatedUser();
        List<Post> posts = postRepository.findByUserUsernameOrderByCreatedAtDesc(username);
        return mapToDTOs(posts, currentUser);
    }

    @Transactional
    public PostDTO createPost(PostDTO dto, MultipartFile file) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to create a post");
        }
        User user = userRepository.findById(authUser.getId()).orElseThrow();

        String imageUrl = dto.getImage();
        if (file != null && !file.isEmpty()) {
            imageUrl = cloudinaryService.uploadFile(file);
        }

        if (imageUrl == null || imageUrl.isBlank()) {
            imageUrl = "/images/photo-1500530855697-b586d89ba3ee.jpg";
        }

        Post post = Post.builder()
                .user(user)
                .image(imageUrl)
                .caption(dto.getCaption())
                .location(dto.getLocation() != null ? dto.getLocation() : "Chennai, India")
                .likes(0)
                .comments(0)
                .hashtags(dto.getHashtags() != null ? dto.getHashtags() : new ArrayList<>())
                .build();

        post = postRepository.save(post);

        user.setPostsCount((user.getPostsCount() != null ? user.getPostsCount() : 0) + 1);
        userRepository.save(user);

        return mapToDTO(post, false, false, List.of());
    }

    @Transactional
    public PostDTO toggleLike(Long postId) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to like posts");
        }
        User currentUser = userRepository.findById(authUser.getId()).orElseThrow();
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new RuntimeException("Post not found: " + postId));

        boolean isLiked = post.getLikedByUsers().stream().anyMatch(u -> u.getId().equals(currentUser.getId()));
        if (isLiked) {
            post.getLikedByUsers().removeIf(u -> u.getId().equals(currentUser.getId()));
            post.setLikes(Math.max(0, (post.getLikes() != null ? post.getLikes() : 1) - 1));
        } else {
            post.getLikedByUsers().add(currentUser);
            post.setLikes((post.getLikes() != null ? post.getLikes() : 0) + 1);

            // Send notification to author if not liking own post
            if (!post.getUser().getId().equals(currentUser.getId())) {
                notificationRepository.save(Notification.builder()
                        .recipient(post.getUser())
                        .actor(currentUser)
                        .type("LIKE")
                        .message("liked your photo.")
                        .targetImage(post.getImage())
                        .build());
            }
        }

        post = postRepository.save(post);
        boolean nowLiked = !isLiked;
        List<Long> postIds = post.getId() != null ? List.of(post.getId()) : List.of();
        List<CommentDTO> comments = postIds.isEmpty()
                ? List.of()
                : commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(postIds)
                        .stream()
                        .map(this::toCommentDTO)
                        .collect(Collectors.toList());
        Set<Long> savedPostIds = postIds.isEmpty()
                ? Set.of()
                : postRepository.findSavedPostIdsByUserAndPostIds(currentUser.getId(), postIds);
        boolean isSaved = savedPostIds != null && post.getId() != null && savedPostIds.contains(post.getId());
        return mapToDTO(post, nowLiked, isSaved, comments);
    }

    @Transactional
    public boolean toggleSave(Long postId) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to save posts");
        }
        User currentUser = userRepository.findById(authUser.getId()).orElseThrow();

        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new RuntimeException("Post not found: " + postId));

        boolean isSaved = currentUser.getSavedPosts().stream().anyMatch(p -> p.getId().equals(post.getId()));
        if (isSaved) {
            currentUser.getSavedPosts().removeIf(p -> p.getId().equals(post.getId()));
        } else {
            currentUser.getSavedPosts().add(post);
        }

        userRepository.save(currentUser);
        return !isSaved;
    }

    @Transactional
    public CommentDTO addComment(Long postId, String text) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to add a comment");
        }
        User currentUser = userRepository.findById(authUser.getId()).orElseThrow();

        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new RuntimeException("Post not found: " + postId));

        Comment comment = Comment.builder()
                .post(post)
                .user(currentUser)
                .text(text)
                .build();

        comment = commentRepository.save(comment);

        post.setComments((post.getComments() != null ? post.getComments() : 0) + 1);
        postRepository.save(post);

        // Notification
        if (!post.getUser().getId().equals(currentUser.getId())) {
            notificationRepository.save(Notification.builder()
                    .recipient(post.getUser())
                    .actor(currentUser)
                    .type("COMMENT")
                    .message("commented: \"" + (text.length() > 30 ? text.substring(0, 30) + "..." : text) + "\"")
                    .targetImage(post.getImage())
                    .build());
        }

        return CommentDTO.builder()
                .id(String.valueOf(comment.getId()))
                .username(currentUser.getUsername())
                .text(comment.getText())
                .time("Just now")
                .build();
    }

    @Transactional
    public void deletePost(Long postId) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to delete posts");
        }
        Post post = postRepository.findById(postId)
                .orElseThrow(() -> new RuntimeException("Post not found: " + postId));

        if (!post.getUser().getId().equals(authUser.getId())) {
            throw new RuntimeException("Forbidden: You can only delete your own posts");
        }

        // Clean up any references in user_saved_posts without scanning all users
        postRepository.deleteSavedReferencesByPostId(postId);

        User author = post.getUser();
        author.setPostsCount(Math.max(0, (author.getPostsCount() != null ? author.getPostsCount() : 1) - 1));
        userRepository.save(author);

        postRepository.delete(post);
    }

    private List<PostDTO> mapToDTOs(List<Post> posts, User currentUser) {
        if (posts == null || posts.isEmpty()) {
            return List.of();
        }

        List<Long> postIds = posts.stream()
                .map(Post::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());

        Map<Long, List<CommentDTO>> commentsByPostId = new HashMap<>();
        Set<Long> likedPostIds = Collections.emptySet();
        Set<Long> savedPostIds = Collections.emptySet();

        if (!postIds.isEmpty()) {
            List<Comment> allComments = commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(postIds);
            if (allComments != null) {
                for (Comment comment : allComments) {
                    if (comment.getPost() != null && comment.getPost().getId() != null) {
                        commentsByPostId
                                .computeIfAbsent(comment.getPost().getId(), key -> new ArrayList<>())
                                .add(toCommentDTO(comment));
                    }
                }
            }

            if (currentUser != null && currentUser.getId() != null) {
                Set<Long> fetchedLiked = postRepository.findLikedPostIdsByUserAndPostIds(currentUser.getId(), postIds);
                likedPostIds = fetchedLiked != null ? fetchedLiked : Collections.emptySet();

                Set<Long> fetchedSaved = postRepository.findSavedPostIdsByUserAndPostIds(currentUser.getId(), postIds);
                savedPostIds = fetchedSaved != null ? fetchedSaved : Collections.emptySet();
            }
        }

        final Set<Long> finalLikedIds = likedPostIds;
        final Set<Long> finalSavedIds = savedPostIds;

        return posts.stream()
                .map(post -> mapToDTO(
                        post,
                        finalLikedIds.contains(post.getId()),
                        finalSavedIds.contains(post.getId()),
                        commentsByPostId.getOrDefault(post.getId(), List.of())
                ))
                .collect(Collectors.toList());
    }

    private PostDTO mapToDTO(Post post, boolean isLiked, boolean isSaved, List<CommentDTO> comments) {
        User author = post.getUser();
        List<CommentDTO> commentDTOs = comments != null ? new ArrayList<>(comments) : new ArrayList<>();
        List<String> hashtags = post.getHashtags() != null ? new ArrayList<>(post.getHashtags()) : new ArrayList<>();

        return PostDTO.builder()
                .id(String.valueOf(post.getId()))
                .userId(author != null && author.getId() != null ? String.valueOf(author.getId()) : null)
                .username(author != null ? author.getUsername() : null)
                .profilePic(author != null ? author.getProfilePic() : null)
                .image(post.getImage())
                .caption(post.getCaption())
                .location(post.getLocation())
                .likes(post.getLikes() != null ? post.getLikes() : 0)
                .comments(post.getComments() != null ? post.getComments() : commentDTOs.size())
                .commentsList(commentDTOs)
                .timestamp(formatTimeAgo(post.getCreatedAt()))
                .hashtags(hashtags)
                .isLiked(isLiked)
                .isSaved(isSaved)
                .build();
    }

    private CommentDTO toCommentDTO(Comment comment) {
        return CommentDTO.builder()
                .id(String.valueOf(comment.getId()))
                .username(comment.getUser() != null ? comment.getUser().getUsername() : null)
                .text(comment.getText())
                .time(formatTimeAgo(comment.getCreatedAt()))
                .build();
    }

    private String formatTimeAgo(LocalDateTime time) {
        if (time == null) return "2h";
        Duration duration = Duration.between(time, LocalDateTime.now());
        long seconds = duration.getSeconds();
        if (seconds < 60) return "Just now";
        long minutes = seconds / 60;
        if (minutes < 60) return minutes + "m";
        long hours = minutes / 60;
        if (hours < 24) return hours + "h";
        long days = hours / 24;
        return days + "d";
    }
}
