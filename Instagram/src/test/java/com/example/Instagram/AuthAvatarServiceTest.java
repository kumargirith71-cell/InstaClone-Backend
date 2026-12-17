package com.example.Instagram;

import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.Uploader;
import com.example.Instagram.config.JwtUtils;
import com.example.Instagram.controller.AuthController;
import com.example.Instagram.controller.UserController;
import com.example.Instagram.dto.AuthResponse;
import com.example.Instagram.dto.OtpResponse;
import com.example.Instagram.dto.RegisterRequest;
import com.example.Instagram.dto.VerifyOtpRequest;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.UserRepository;
import com.example.Instagram.service.AuthService;
import com.example.Instagram.service.CloudinaryService;
import com.example.Instagram.service.EmailService;
import com.example.Instagram.service.OtpRedisService;
import com.example.Instagram.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthAvatarServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtUtils jwtUtils;
    @Mock
    private OtpRedisService otpRedisService;
    @Mock
    private EmailService emailService;
    @Mock
    private UserService userService;
    @Mock
    private CloudinaryService mockedCloudinaryService;
    @Mock
    private Cloudinary cloudinary;

    private AuthService createAuthService() {
        return new AuthService(userRepository, passwordEncoder, jwtUtils, otpRedisService, emailService);
    }

    @Test
    void sendRegistrationOtp_preservesProfilePicInPendingRegistration() {
        AuthService authService = createAuthService();
        RegisterRequest request = new RegisterRequest(
                "alice",
                "Alice",
                "Alice@Example.com",
                "secret123",
                "  https://res.cloudinary.com/demo/image/upload/v1/instagram_avatars/alice.webp  "
        );

        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(otpRedisService.isLockedOut("reg", "alice@example.com")).thenReturn(false);
        when(otpRedisService.tryAcquireResend("reg", "alice@example.com")).thenReturn(1L);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded-pw");

        OtpResponse response = authService.sendRegistrationOtp(request);

        ArgumentCaptor<RegisterRequest> pendingCaptor = ArgumentCaptor.forClass(RegisterRequest.class);
        verify(otpRedisService).saveRegistrationOtp(eq("alice@example.com"), anyString(), pendingCaptor.capture());

        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/instagram_avatars/alice.webp",
                pendingCaptor.getValue().getProfilePic());
        assertEquals("alice@example.com", response.getEmail());
    }

    @Test
    void verifyRegistrationOtp_savesPendingProfilePicOnCreatedUser() {
        AuthService authService = createAuthService();
        String expectedUrl = "https://res.cloudinary.com/demo/image/upload/v1/instagram_avatars/alice.webp";
        RegisterRequest pending = new RegisterRequest(
                "alice",
                "Alice",
                "alice@example.com",
                "encoded-pw",
                "  " + expectedUrl + "  "
        );

        when(otpRedisService.isLockedOut("reg", "alice@example.com")).thenReturn(false);
        when(otpRedisService.getRegistrationOtp("alice@example.com")).thenReturn("123456");
        when(otpRedisService.getPendingRegistration("alice@example.com")).thenReturn(pending);
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(42L);
            return u;
        });
        when(jwtUtils.generateToken("alice")).thenReturn("jwt-token");

        AuthResponse response = authService.verifyRegistrationOtp(new VerifyOtpRequest("alice@example.com", "123456"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertEquals(expectedUrl, userCaptor.getValue().getProfilePic());
        assertEquals(expectedUrl, response.getProfilePic());
        assertEquals("jwt-token", response.getToken());
    }

    @Test
    void verifyRegistrationOtp_whenPendingProfilePicBlank_savesNull() {
        AuthService authService = createAuthService();
        RegisterRequest pending = new RegisterRequest(
                "bob",
                "Bob",
                "bob@example.com",
                "encoded-pw",
                "   "
        );

        when(otpRedisService.isLockedOut("reg", "bob@example.com")).thenReturn(false);
        when(otpRedisService.getRegistrationOtp("bob@example.com")).thenReturn("654321");
        when(otpRedisService.getPendingRegistration("bob@example.com")).thenReturn(pending);
        when(userRepository.existsByUsername("bob")).thenReturn(false);
        when(userRepository.existsByEmail("bob@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtils.generateToken("bob")).thenReturn("jwt-token");

        AuthResponse response = authService.verifyRegistrationOtp(new VerifyOtpRequest("bob@example.com", "654321"));

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertNull(userCaptor.getValue().getProfilePic());
        assertNull(response.getProfilePic());
    }

    @Test
    void register_savesProfilePicOnCreatedUser() {
        AuthService authService = createAuthService();
        String expectedUrl = "https://res.cloudinary.com/demo/image/upload/v1/instagram_avatars/charlie.webp";
        RegisterRequest request = new RegisterRequest(
                "charlie",
                "Charlie",
                "Charlie@Example.com",
                "secret123",
                "  " + expectedUrl + "  "
        );

        when(userRepository.existsByUsername("charlie")).thenReturn(false);
        when(userRepository.existsByEmail("Charlie@Example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded-pw");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(99L);
            return u;
        });
        when(jwtUtils.generateToken("charlie")).thenReturn("jwt-charlie");

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertEquals(expectedUrl, userCaptor.getValue().getProfilePic());
        assertEquals(expectedUrl, response.getProfilePic());
        assertEquals("charlie@example.com", response.getEmail());
    }

    @Test
    void register_whenProfilePicBlank_savesNull() {
        AuthService authService = createAuthService();
        RegisterRequest request = new RegisterRequest("dave", "Dave", "dave@example.com", "secret123", "   ");

        when(userRepository.existsByUsername("dave")).thenReturn(false);
        when(userRepository.existsByEmail("dave@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("encoded-pw");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
        when(jwtUtils.generateToken("dave")).thenReturn("jwt-dave");

        AuthResponse response = authService.register(request);

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(userCaptor.capture());
        assertNull(userCaptor.getValue().getProfilePic());
        assertNull(response.getProfilePic());
    }

    @Test
    void uploadRegistrationAvatar_rejectsEmptyFile() {
        AuthService authService = createAuthService();
        AuthController controller = new AuthController(authService, userService, mockedCloudinaryService);
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> controller.uploadRegistrationAvatar(emptyFile));

        assertTrue(ex.getMessage().contains("select an image"));
        verifyNoInteractions(mockedCloudinaryService);
    }

    @Test
    void uploadRegistrationAvatar_rejectsNonImageFile() {
        AuthService authService = createAuthService();
        AuthController controller = new AuthController(authService, userService, mockedCloudinaryService);
        MockMultipartFile textFile = new MockMultipartFile("file", "notes.txt", "text/plain", "hello".getBytes());

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> controller.uploadRegistrationAvatar(textFile));

        assertTrue(ex.getMessage().contains("Only image files"));
        verifyNoInteractions(mockedCloudinaryService);
    }

    @Test
    void uploadRegistrationAvatar_rejectsOversizedFile() {
        AuthService authService = createAuthService();
        AuthController controller = new AuthController(authService, userService, mockedCloudinaryService);
        MultipartFile bigFile = mock(MultipartFile.class);
        when(bigFile.isEmpty()).thenReturn(false);
        when(bigFile.getContentType()).thenReturn("image/png");
        when(bigFile.getSize()).thenReturn(CloudinaryService.MAX_AVATAR_BYTES + 1);

        RuntimeException ex = assertThrows(RuntimeException.class,
                () -> controller.uploadRegistrationAvatar(bigFile));

        assertTrue(ex.getMessage().contains("5MB"));
        verifyNoInteractions(mockedCloudinaryService);
    }

    @Test
    void uploadRegistrationAvatar_returnsProfilePicUrlOnValidUpload() {
        AuthService authService = createAuthService();
        AuthController controller = new AuthController(authService, userService, mockedCloudinaryService);
        MockMultipartFile imageFile = new MockMultipartFile(
                "file", "avatar.jpg", "image/jpeg", new byte[]{1, 2, 3, 4}
        );
        String expectedUrl = "https://res.cloudinary.com/demo/image/upload/instagram_avatars/avatar.webp";
        when(mockedCloudinaryService.uploadAvatar(imageFile)).thenReturn(expectedUrl);

        ResponseEntity<Map<String, String>> response = controller.uploadRegistrationAvatar(imageFile);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(expectedUrl, response.getBody().get("profilePic"));
        verify(mockedCloudinaryService).uploadAvatar(imageFile);
    }

    @Test
    void userControllerUploadAvatar_validatesAndUsesUploadAvatar() {
        UserController userController = new UserController(userService, mockedCloudinaryService);
        MockMultipartFile invalidFile = new MockMultipartFile("file", "doc.pdf", "application/pdf", new byte[]{1, 2});

        assertThrows(RuntimeException.class, () -> userController.uploadAvatar(invalidFile));
        verifyNoInteractions(mockedCloudinaryService);

        MockMultipartFile validFile = new MockMultipartFile("file", "pic.png", "image/png", new byte[]{1, 2, 3});
        String expectedUrl = "https://res.cloudinary.com/demo/image/upload/instagram_avatars/pic.webp";
        when(mockedCloudinaryService.uploadAvatar(validFile)).thenReturn(expectedUrl);

        ResponseEntity<Map<String, String>> response = userController.uploadAvatar(validFile);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(expectedUrl, response.getBody().get("profilePic"));
        verify(mockedCloudinaryService).uploadAvatar(validFile);
        verify(mockedCloudinaryService, never()).uploadFile(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void cloudinaryServiceUploadAvatar_passesCompactAvatarOptionsAndThrowsOnFailure() throws IOException {
        Uploader uploader = mock(Uploader.class);
        when(cloudinary.uploader()).thenReturn(uploader);

        MockMultipartFile validFile = new MockMultipartFile("file", "avatar.webp", "image/webp", new byte[]{10, 20, 30});
        String expectedUrl = "https://res.cloudinary.com/demo/image/upload/instagram_avatars/avatar.webp";
        when(uploader.upload(any(byte[].class), any(Map.class))).thenReturn(Map.of("secure_url", expectedUrl));

        CloudinaryService service = new CloudinaryService(cloudinary);
        String actualUrl = service.uploadAvatar(validFile);

        assertEquals(expectedUrl, actualUrl);

        ArgumentCaptor<Map<String, Object>> optionsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(uploader).upload(any(byte[].class), optionsCaptor.capture());

        Map<String, Object> options = optionsCaptor.getValue();
        assertEquals("instagram_avatars", options.get("folder"));
        assertEquals("image", options.get("resource_type"));
        Transformation<?> transformation = assertInstanceOf(Transformation.class, options.get("transformation"));
        String generated = transformation.generate();
        assertTrue(generated.contains("w_400"));
        assertTrue(generated.contains("h_400"));
        assertTrue(generated.contains("c_limit"));
        assertTrue(generated.contains("q_auto:good"));
        assertTrue(generated.contains("f_auto"));

        when(uploader.upload(any(byte[].class), any(Map.class))).thenThrow(new IOException("Cloudinary timeout"));
        RuntimeException failure = assertThrows(RuntimeException.class, () -> service.uploadAvatar(validFile));
        assertEquals("Failed to upload avatar", failure.getMessage());
    }
}
