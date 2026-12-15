package com.example.Instagram.config;

import com.example.Instagram.model.User;
import com.example.Instagram.repository.UserRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Optional;

@Component
@RequiredArgsConstructor
public class OAuth2AuthenticationSuccessHandler extends SimpleUrlAuthenticationSuccessHandler {

    private final JwtUtils jwtUtils;
    private final UserRepository userRepository;

    @Value("${app.oauth2.redirect-uri:http://localhost:5173/oauth2/redirect}")
    private String redirectUri;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        OAuth2User oAuth2User = (OAuth2User) authentication.getPrincipal();

        String email = oAuth2User.getAttribute("email");
        String name = oAuth2User.getAttribute("name");
        String picture = oAuth2User.getAttribute("picture");

        if (email == null) {
            email = oAuth2User.getName() + "@gmail.com";
        }

        String username = email.split("@")[0].toLowerCase().replaceAll("[^a-zA-Z0-9_]", "_");

        Optional<User> userOpt = userRepository.findByEmail(email);
        User user;
        if (userOpt.isPresent()) {
            user = userOpt.get();
            if (picture != null && (user.getProfilePic() == null || user.getProfilePic().startsWith("/images"))) {
                user.setProfilePic(picture);
                userRepository.save(user);
            }
        } else {
            // Ensure unique username
            String finalUsername = username;
            int counter = 1;
            while (userRepository.existsByUsername(finalUsername)) {
                finalUsername = username + counter++;
            }

            user = User.builder()
                    .username(finalUsername)
                    .name(name != null ? name : finalUsername)
                    .email(email)
                    .profilePic(picture != null ? picture : null)
                    .bio("Hey there! I joined Instagram via Google.")
                    .provider("GOOGLE")
                    .build();
            user = userRepository.save(user);
        }

        String token = jwtUtils.generateToken(user.getUsername());

        String targetUrl = UriComponentsBuilder.fromUriString(redirectUri)
                .queryParam("token", token)
                .build().toUriString();

        getRedirectStrategy().sendRedirect(request, response, targetUrl);
    }
}
