package com.example.Instagram.service;

import com.example.Instagram.dto.HighlightDTO;
import com.example.Instagram.model.Highlight;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.HighlightRepository;
import com.example.Instagram.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class HighlightService {

    private final HighlightRepository highlightRepository;
    private final UserRepository userRepository;
    private final AuthService authService;

    @Transactional(readOnly = true)
    public List<HighlightDTO> getUserHighlights(String username) {
        return highlightRepository.findByUserUsernameOrderByCreatedAtAsc(username)
                .stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<HighlightDTO> getMyHighlights() {
        User user = authService.getCurrentAuthenticatedUser();
        if (user == null) return List.of();
        return highlightRepository.findByUserOrderByCreatedAtAsc(user)
                .stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
    }

    @Transactional
    public HighlightDTO addHighlight(HighlightDTO dto) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) {
            throw new RuntimeException("Unauthorized: Please sign in to add a highlight");
        }
        User user = userRepository.findById(authUser.getId()).orElseThrow();

        Highlight highlight = Highlight.builder()
                .user(user)
                .title(dto.getTitle() != null && !dto.getTitle().isBlank() ? dto.getTitle().trim() : "Highlight")
                .image(dto.getImage() != null && !dto.getImage().isBlank() ? dto.getImage() : "/images/photo-1500530855697-b586d89ba3ee.jpg")
                .build();

        highlight = highlightRepository.save(highlight);
        return mapToDTO(highlight);
    }

    @Transactional
    public void deleteHighlight(Long id) {
        User authUser = authService.getCurrentAuthenticatedUser();
        if (authUser == null) throw new RuntimeException("Unauthorized");
        Highlight highlight = highlightRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Highlight not found: " + id));
        if (!highlight.getUser().getId().equals(authUser.getId())) {
            throw new RuntimeException("Forbidden: You can only delete your own highlights");
        }
        highlightRepository.delete(highlight);
    }

    private HighlightDTO mapToDTO(Highlight h) {
        return HighlightDTO.builder()
                .id(String.valueOf(h.getId()))
                .username(h.getUser().getUsername())
                .title(h.getTitle())
                .image(h.getImage())
                .build();
    }
}
