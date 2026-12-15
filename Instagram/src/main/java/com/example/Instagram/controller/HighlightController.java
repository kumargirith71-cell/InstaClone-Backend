package com.example.Instagram.controller;

import com.example.Instagram.dto.HighlightDTO;
import com.example.Instagram.service.HighlightService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/highlights")
@RequiredArgsConstructor
public class HighlightController {

    private final HighlightService highlightService;

    @GetMapping
    public ResponseEntity<List<HighlightDTO>> getMyHighlights() {
        return ResponseEntity.ok(highlightService.getMyHighlights());
    }

    @GetMapping("/user/{username}")
    public ResponseEntity<List<HighlightDTO>> getUserHighlights(@PathVariable String username) {
        return ResponseEntity.ok(highlightService.getUserHighlights(username));
    }

    @PostMapping
    public ResponseEntity<HighlightDTO> addHighlight(@RequestBody HighlightDTO dto) {
        return ResponseEntity.ok(highlightService.addHighlight(dto));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deleteHighlight(@PathVariable Long id) {
        highlightService.deleteHighlight(id);
        return ResponseEntity.ok(Map.of("message", "Highlight deleted successfully"));
    }
}
