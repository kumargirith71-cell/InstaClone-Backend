package com.example.Instagram.controller;

import com.example.Instagram.dto.StoryDTO;
import com.example.Instagram.service.StoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/story")
@RequiredArgsConstructor
public class StoryController {

    private final StoryService storyService;

    @GetMapping
    public ResponseEntity<List<StoryDTO>> getActiveStories() {
        return ResponseEntity.ok(storyService.getActiveStories());
    }

    @PostMapping(consumes = {"application/json"})
    public ResponseEntity<StoryDTO> createStoryJson(@RequestBody StoryDTO dto) {
        return ResponseEntity.ok(storyService.createStory(dto, null));
    }

    @PostMapping(consumes = {"multipart/form-data"})
    public ResponseEntity<StoryDTO> createStoryMultipart(@RequestParam(value = "file", required = false) MultipartFile file,
                                                         @RequestParam(value = "image", required = false) String image) {
        StoryDTO dto = StoryDTO.builder().image(image).build();
        return ResponseEntity.ok(storyService.createStory(dto, file));
    }

    @PostMapping("/{id}/view")
    public ResponseEntity<Map<String, String>> markViewed(@PathVariable Long id) {
        storyService.markStoryViewed(id);
        return ResponseEntity.ok(Map.of("message", "Story viewed"));
    }
}
