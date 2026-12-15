package com.example.Instagram.service;

import com.example.Instagram.dto.PostDTO;
import com.example.Instagram.model.Comment;
import com.example.Instagram.model.Notification;
import com.example.Instagram.model.Post;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.CommentRepository;
import com.example.Instagram.repository.NotificationRepository;
import com.example.Instagram.repository.PostRepository;
import com.example.Instagram.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {

    @Mock
    private PostRepository postRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AuthService authService;
    @Mock
    private CloudinaryService cloudinaryService;

    @InjectMocks
    private PostService postService;

    @Test
    void getAllPosts_usesBatchQueriesAndPopulatesUserIdCommentsLikedSaved() {
        User currentUser = User.builder().id(1L).username("viewer").email("viewer@example.com").build();
        User author1 = User.builder().id(10L).username("alice").profilePic("alice.png").email("a@example.com").build();
        User author2 = User.builder().id(20L).username("bob").profilePic("bob.png").email("b@example.com").build();

        // Keep likedByUsers / savedPosts unpopulated on entities to verify batch ID lookup is used
        Post post1 = Post.builder()
                .id(101L)
                .user(author1)
                .image("img1.jpg")
                .caption("first")
                .location("Chennai")
                .likes(5)
                .comments(1)
                .hashtags(List.of("travel", "sun"))
                .createdAt(LocalDateTime.now().minusHours(2))
                .build();
        Post post2 = Post.builder()
                .id(102L)
                .user(author2)
                .image("img2.jpg")
                .caption("second")
                .location("Mumbai")
                .likes(2)
                .comments(1)
                .hashtags(List.of("food"))
                .createdAt(LocalDateTime.now().minusHours(1))
                .build();

        Comment comment1 = Comment.builder()
                .id(1001L)
                .post(post1)
                .user(author2)
                .text("Nice shot!")
                .createdAt(LocalDateTime.now().minusMinutes(30))
                .build();
        Comment comment2 = Comment.builder()
                .id(1002L)
                .post(post2)
                .user(currentUser)
                .text("Looks great")
                .createdAt(LocalDateTime.now().minusMinutes(10))
                .build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(postRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(post1, post2));
        when(commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(List.of(101L, 102L)))
                .thenReturn(List.of(comment1, comment2));
        when(postRepository.findLikedPostIdsByUserAndPostIds(1L, List.of(101L, 102L)))
                .thenReturn(Set.of(101L));
        when(postRepository.findSavedPostIdsByUserAndPostIds(1L, List.of(101L, 102L)))
                .thenReturn(Set.of(102L));

        List<PostDTO> result = postService.getAllPosts();

        assertEquals(2, result.size());

        PostDTO dto1 = result.get(0);
        assertEquals("101", dto1.getId());
        assertEquals("10", dto1.getUserId());
        assertEquals("alice", dto1.getUsername());
        assertTrue(dto1.getIsLiked());
        assertFalse(dto1.getIsSaved());
        assertEquals(List.of("travel", "sun"), dto1.getHashtags());
        assertEquals(1, dto1.getCommentsList().size());
        assertEquals("Nice shot!", dto1.getCommentsList().get(0).getText());
        assertEquals("bob", dto1.getCommentsList().get(0).getUsername());

        PostDTO dto2 = result.get(1);
        assertEquals("102", dto2.getId());
        assertEquals("20", dto2.getUserId());
        assertEquals("bob", dto2.getUsername());
        assertFalse(dto2.getIsLiked());
        assertTrue(dto2.getIsSaved());
        assertEquals(1, dto2.getCommentsList().size());
        assertEquals("viewer", dto2.getCommentsList().get(0).getUsername());

        verify(commentRepository).findByPostIdsWithUserOrderByCreatedAtAsc(List.of(101L, 102L));
        verify(commentRepository, never()).findByPostOrderByCreatedAtAsc(any());
        verify(postRepository).findLikedPostIdsByUserAndPostIds(1L, List.of(101L, 102L));
        verify(postRepository).findSavedPostIdsByUserAndPostIds(1L, List.of(101L, 102L));
    }

    @Test
    void getAllPosts_whenNoPosts_skipsBatchQueries() {
        User currentUser = User.builder().id(1L).username("viewer").email("viewer@example.com").build();
        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(postRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

        List<PostDTO> result = postService.getAllPosts();

        assertTrue(result.isEmpty());
        verifyNoInteractions(commentRepository);
        verify(postRepository, never()).findLikedPostIdsByUserAndPostIds(anyLong(), anyList());
        verify(postRepository, never()).findSavedPostIdsByUserAndPostIds(anyLong(), anyList());
    }

    @Test
    void getAllPosts_whenCurrentUserNull_skipsLikeSaveBatchQueries() {
        User author = User.builder().id(10L).username("alice").email("a@example.com").build();
        Post post = Post.builder().id(101L).user(author).image("img.jpg").createdAt(LocalDateTime.now()).build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(null);
        when(postRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(post));
        when(commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(List.of(101L))).thenReturn(List.of());

        List<PostDTO> result = postService.getAllPosts();

        assertEquals(1, result.size());
        assertEquals("10", result.get(0).getUserId());
        assertFalse(result.get(0).getIsLiked());
        assertFalse(result.get(0).getIsSaved());
        verify(postRepository, never()).findLikedPostIdsByUserAndPostIds(anyLong(), anyList());
        verify(postRepository, never()).findSavedPostIdsByUserAndPostIds(anyLong(), anyList());
    }

    @Test
    void getPostsByUsername_usesBatchQueries() {
        User currentUser = User.builder().id(1L).username("viewer").email("v@example.com").build();
        User author = User.builder().id(10L).username("alice").email("a@example.com").build();
        Post post = Post.builder().id(201L).user(author).image("img.jpg").createdAt(LocalDateTime.now()).build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(postRepository.findByUserUsernameOrderByCreatedAtDesc("alice")).thenReturn(List.of(post));
        when(commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(List.of(201L))).thenReturn(List.of());
        when(postRepository.findLikedPostIdsByUserAndPostIds(1L, List.of(201L))).thenReturn(Set.of(201L));
        when(postRepository.findSavedPostIdsByUserAndPostIds(1L, List.of(201L))).thenReturn(Set.of());

        List<PostDTO> result = postService.getPostsByUsername("alice");

        assertEquals(1, result.size());
        assertEquals("10", result.get(0).getUserId());
        assertTrue(result.get(0).getIsLiked());
        assertFalse(result.get(0).getIsSaved());
        verify(commentRepository, never()).findByPostOrderByCreatedAtAsc(any());
    }

    @Test
    void getPostById_usesBatchQueriesAndThrowsWhenMissing() {
        User currentUser = User.builder().id(1L).username("viewer").email("v@example.com").build();
        User author = User.builder().id(10L).username("alice").email("a@example.com").build();
        Post post = Post.builder().id(301L).user(author).image("img.jpg").createdAt(LocalDateTime.now()).build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(postRepository.findById(301L)).thenReturn(Optional.of(post));
        when(commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(List.of(301L))).thenReturn(List.of());
        when(postRepository.findLikedPostIdsByUserAndPostIds(1L, List.of(301L))).thenReturn(Set.of());
        when(postRepository.findSavedPostIdsByUserAndPostIds(1L, List.of(301L))).thenReturn(Set.of(301L));

        PostDTO dto = postService.getPostById(301L);

        assertEquals("301", dto.getId());
        assertEquals("10", dto.getUserId());
        assertFalse(dto.getIsLiked());
        assertTrue(dto.getIsSaved());
        verify(commentRepository, never()).findByPostOrderByCreatedAtAsc(any());

        when(postRepository.findById(999L)).thenReturn(Optional.empty());
        RuntimeException ex = assertThrows(RuntimeException.class, () -> postService.getPostById(999L));
        assertTrue(ex.getMessage().contains("Post not found"));
    }

    @Test
    void getAllPosts_doesNotTouchLazyEntitySets() {
        User currentUser = mock(User.class);
        when(currentUser.getId()).thenReturn(1L);

        User author = User.builder().id(10L).username("alice").email("a@example.com").build();
        Post post = mock(Post.class);
        when(post.getId()).thenReturn(401L);
        when(post.getUser()).thenReturn(author);
        when(post.getImage()).thenReturn("img.jpg");
        when(post.getHashtags()).thenReturn(new ArrayList<>());
        when(post.getCreatedAt()).thenReturn(LocalDateTime.now());

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(postRepository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(post));
        when(commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(List.of(401L))).thenReturn(List.of());
        when(postRepository.findLikedPostIdsByUserAndPostIds(1L, List.of(401L))).thenReturn(Set.of(401L));
        when(postRepository.findSavedPostIdsByUserAndPostIds(1L, List.of(401L))).thenReturn(Set.of());

        List<PostDTO> result = postService.getAllPosts();

        assertEquals(1, result.size());
        assertTrue(result.get(0).getIsLiked());
        verify(post, never()).getLikedByUsers();
        verify(currentUser, never()).getSavedPosts();
    }

    @Test
    void toggleLike_updatesCountCreatesNotificationAndMapsDto() {
        User liker = User.builder().id(2L).username("liker").email("l@example.com").build();
        User author = User.builder().id(10L).username("author").email("a@example.com").build();
        Post post = Post.builder()
                .id(501L)
                .user(author)
                .image("pic.jpg")
                .likes(0)
                .likedByUsers(new HashSet<>())
                .createdAt(LocalDateTime.now())
                .build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(liker);
        when(userRepository.findById(2L)).thenReturn(Optional.of(liker));
        when(postRepository.findById(501L)).thenReturn(Optional.of(post));
        when(postRepository.save(any(Post.class))).thenAnswer(inv -> inv.getArgument(0));
        when(commentRepository.findByPostIdsWithUserOrderByCreatedAtAsc(List.of(501L))).thenReturn(List.of());
        when(postRepository.findSavedPostIdsByUserAndPostIds(2L, List.of(501L))).thenReturn(Set.of(501L));

        PostDTO result = postService.toggleLike(501L);

        assertEquals(1, result.getLikes());
        assertTrue(result.getIsLiked());
        assertTrue(result.getIsSaved());
        assertEquals("10", result.getUserId());
        verify(notificationRepository).save(any(Notification.class));
    }

    @Test
    void deletePost_whenUnauthenticated_throwsUnauthorized() {
        when(authService.getCurrentAuthenticatedUser()).thenReturn(null);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> postService.deletePost(1L));
        assertTrue(ex.getMessage().startsWith("Unauthorized"));
        verifyNoInteractions(postRepository);
    }

    @Test
    void deletePost_whenNotOwner_throwsForbiddenAndDoesNotDelete() {
        User otherUser = User.builder().id(99L).username("other").email("o@example.com").build();
        User owner = User.builder().id(10L).username("owner").email("own@example.com").postsCount(2).build();
        Post post = Post.builder().id(601L).user(owner).image("img.jpg").build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(otherUser);
        when(postRepository.findById(601L)).thenReturn(Optional.of(post));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> postService.deletePost(601L));
        assertTrue(ex.getMessage().startsWith("Forbidden"));
        verify(postRepository, never()).deleteSavedReferencesByPostId(anyLong());
        verify(postRepository, never()).delete(any());
        verify(userRepository, never()).findAll();
    }

    @Test
    void deletePost_whenOwner_usesTargetedCleanupAndNeverCallsUserFindAll() {
        User owner = User.builder().id(10L).username("owner").email("own@example.com").postsCount(3).build();
        Post post = Post.builder().id(601L).user(owner).image("img.jpg").build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(owner);
        when(postRepository.findById(601L)).thenReturn(Optional.of(post));

        postService.deletePost(601L);

        verify(postRepository).deleteSavedReferencesByPostId(601L);
        verify(userRepository, never()).findAll();
        assertEquals(2, owner.getPostsCount());
        verify(userRepository).save(owner);
        verify(postRepository).delete(post);
    }
}
