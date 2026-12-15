package com.example.Instagram.service;

import com.example.Instagram.dto.StoryDTO;
import com.example.Instagram.model.Story;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.StoryRepository;
import com.example.Instagram.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoryServiceTest {

    @Mock
    private StoryRepository storyRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AuthService authService;
    @Mock
    private CloudinaryService cloudinaryService;

    @InjectMocks
    private StoryService storyService;

    @Test
    void getActiveStories_whenUnauthenticated_throwsUnauthorized() {
        when(authService.getCurrentAuthenticatedUser()).thenReturn(null);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> storyService.getActiveStories());
        assertTrue(ex.getMessage().startsWith("Unauthorized"));
        verifyNoInteractions(storyRepository);
    }

    @Test
    void getActiveStories_filtersBy24hCutoffAndFollowedUsersAndMapsIsViewed() {
        User followed = User.builder().id(2L).username("followed").email("f@example.com").build();
        User stranger = User.builder().id(3L).username("stranger").email("s@example.com").build();
        User currentUser = User.builder()
                .id(1L)
                .username("viewer")
                .email("v@example.com")
                .following(new HashSet<>(Set.of(followed)))
                .build();

        LocalDateTime now = LocalDateTime.now();

        Story ownRecent = Story.builder()
                .id(10L)
                .user(currentUser)
                .image("own.jpg")
                .createdAt(now.minusHours(2))
                .expiresAt(now.plusHours(22))
                .viewers(new HashSet<>())
                .build();

        Story followedRecentViewed = Story.builder()
                .id(11L)
                .user(followed)
                .image("followed.jpg")
                .createdAt(now.minusHours(5))
                .expiresAt(now.plusHours(19))
                .viewers(new HashSet<>(Set.of(currentUser)))
                .build();

        Story followedOlderThan24h = Story.builder()
                .id(12L)
                .user(followed)
                .image("stale.jpg")
                .createdAt(now.minusHours(25))
                .expiresAt(now.plusHours(1))
                .viewers(new HashSet<>())
                .build();

        Story strangerRecent = Story.builder()
                .id(13L)
                .user(stranger)
                .image("stranger.jpg")
                .createdAt(now.minusHours(1))
                .expiresAt(now.plusHours(23))
                .viewers(new HashSet<>())
                .build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(userRepository.findById(1L)).thenReturn(Optional.of(currentUser));
        when(storyRepository.findByExpiresAtAfterOrderByCreatedAtDesc(any(LocalDateTime.class)))
                .thenReturn(List.of(ownRecent, followedRecentViewed, followedOlderThan24h, strangerRecent));

        List<StoryDTO> stories = storyService.getActiveStories();

        assertEquals(2, stories.size());
        assertEquals("10", stories.get(0).getId());
        assertFalse(stories.get(0).getIsViewed());
        assertEquals("11", stories.get(1).getId());
        assertTrue(stories.get(1).getIsViewed());
    }
}
