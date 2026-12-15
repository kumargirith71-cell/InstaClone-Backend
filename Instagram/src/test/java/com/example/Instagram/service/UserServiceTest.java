package com.example.Instagram.service;

import com.example.Instagram.config.JwtUtils;
import com.example.Instagram.dto.UserDTO;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.NotificationRepository;
import com.example.Instagram.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private AuthService authService;
    @Mock
    private JwtUtils jwtUtils;

    @InjectMocks
    private UserService userService;

    @Test
    void getCurrentUserProfile_whenUnauthenticated_throwsUnauthorized() {
        when(authService.getCurrentAuthenticatedUser()).thenReturn(null);

        RuntimeException ex = assertThrows(RuntimeException.class, () -> userService.getCurrentUserProfile());
        assertTrue(ex.getMessage().startsWith("Unauthorized"));
    }

    @Test
    void getCurrentUserProfile_whenAuthenticated_includesOwnEmail() {
        User user = User.builder()
                .id(1L)
                .username("alice")
                .name("Alice")
                .email("alice@example.com")
                .bio("Hi")
                .build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(user);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        UserDTO dto = userService.getCurrentUserProfile();

        assertEquals("1", dto.getId());
        assertEquals("alice", dto.getUsername());
        assertEquals("alice@example.com", dto.getEmail());
    }

    @Test
    void getUserByUsername_hidesEmailAndComputesIsFollowing() {
        User viewer = User.builder().id(1L).username("viewer").email("viewer@example.com").build();
        User target = User.builder()
                .id(2L)
                .username("bob")
                .name("Bob")
                .email("secret-bob@example.com")
                .followers(new HashSet<>(Set.of(viewer)))
                .build();

        when(userRepository.findByUsername("bob")).thenReturn(Optional.of(target));
        when(authService.getCurrentAuthenticatedUser()).thenReturn(viewer);
        when(userRepository.findById(1L)).thenReturn(Optional.of(viewer));

        UserDTO dto = userService.getUserByUsername("bob");

        assertEquals("bob", dto.getUsername());
        assertNull(dto.getEmail());
        assertTrue(dto.getIsFollowing());
    }

    @Test
    void getSuggestions_hidesEmailAvoidsFindAllAndAvoidsLazyFollowersScan() {
        User currentUser = User.builder().id(1L).username("viewer").email("viewer@example.com").build();
        User candidate1 = mock(User.class);
        when(candidate1.getId()).thenReturn(2L);
        when(candidate1.getUsername()).thenReturn("cand1");
        when(candidate1.getName()).thenReturn("Candidate One");

        User candidate2 = mock(User.class);
        when(candidate2.getId()).thenReturn(3L);
        when(candidate2.getUsername()).thenReturn("cand2");
        when(candidate2.getName()).thenReturn("Candidate Two");

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(userRepository.findFollowingUserIds(1L)).thenReturn(Set.of(2L));
        when(userRepository.findSuggestedUsers(1L, PageRequest.of(0, 3)))
                .thenReturn(List.of(candidate1, candidate2));

        List<UserDTO> suggestions = userService.getSuggestions();

        assertEquals(2, suggestions.size());
        assertNull(suggestions.get(0).getEmail());
        assertTrue(suggestions.get(0).getIsFollowing());
        assertNull(suggestions.get(1).getEmail());
        assertFalse(suggestions.get(1).getIsFollowing());

        verify(userRepository, never()).findAll();
        verify(candidate1, never()).getFollowers();
        verify(candidate2, never()).getFollowers();
        verify(userRepository).findFollowingUserIds(1L);
        verify(userRepository).findSuggestedUsers(1L, PageRequest.of(0, 3));
    }

    @Test
    void updateProfile_whenUsernameAlreadyTaken_throwsAndDoesNotSave() {
        User currentUser = User.builder().id(1L).username("alice").email("alice@example.com").build();
        User otherUser = User.builder().id(2L).username("taken_name").email("other@example.com").build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(userRepository.findById(1L)).thenReturn(Optional.of(currentUser));
        when(userRepository.findByUsername("taken_name")).thenReturn(Optional.of(otherUser));

        UserDTO request = UserDTO.builder().username("taken_name").build();

        RuntimeException ex = assertThrows(RuntimeException.class, () -> userService.updateProfile(request));
        assertTrue(ex.getMessage().contains("Username already taken"));
        verify(userRepository, never()).saveAndFlush(any());
        verify(jwtUtils, never()).generateToken(any());
    }

    @Test
    void updateProfile_whenUsernameChangedAndUnique_updatesAndReturnsRefreshedToken() {
        User currentUser = User.builder()
                .id(1L)
                .username("alice")
                .name("Alice")
                .email("alice@example.com")
                .build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(userRepository.findById(1L)).thenReturn(Optional.of(currentUser));
        when(userRepository.findByUsername("alice_new")).thenReturn(Optional.empty());
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtils.generateToken("alice_new")).thenReturn("new-jwt-token");

        UserDTO request = UserDTO.builder()
                .username("  alice_new  ")
                .bio("Updated bio")
                .build();

        UserDTO result = userService.updateProfile(request);

        assertEquals("alice_new", result.getUsername());
        assertEquals("Updated bio", result.getBio());
        assertEquals("alice@example.com", result.getEmail());
        assertEquals("new-jwt-token", result.getToken());
        verify(jwtUtils).generateToken("alice_new");
    }

    @Test
    void updateProfile_whenUsernameUnchanged_doesNotGenerateNewToken() {
        User currentUser = User.builder()
                .id(1L)
                .username("alice")
                .name("Alice")
                .email("alice@example.com")
                .build();

        when(authService.getCurrentAuthenticatedUser()).thenReturn(currentUser);
        when(userRepository.findById(1L)).thenReturn(Optional.of(currentUser));
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserDTO request = UserDTO.builder().username("alice").name("Alice Updated").build();

        UserDTO result = userService.updateProfile(request);

        assertEquals("Alice Updated", result.getName());
        assertNull(result.getToken());
        assertNotNull(result.getEmail());
        verify(jwtUtils, never()).generateToken(any());
    }
}
