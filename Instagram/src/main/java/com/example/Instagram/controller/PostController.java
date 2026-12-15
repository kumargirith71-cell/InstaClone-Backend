package com.example.Instagram.controller;

import com.example.Instagram.dto.CommentDTO;
import com.example.Instagram.dto.PostDTO;
import com.example.Instagram.service.PostService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/posts")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;

    @GetMapping
    public ResponseEntity<List<PostDTO>> getAllPosts() {
        return ResponseEntity.ok(postService.getAllPosts());
    }

    @GetMapping("/{id}")
    public ResponseEntity<PostDTO> getPostById(@PathVariable Long id) {
        return ResponseEntity.ok(postService.getPostById(id));
    }

    @GetMapping("/user/{username}")
    public ResponseEntity<List<PostDTO>> getPostsByUsername(@PathVariable String username) {
        return ResponseEntity.ok(postService.getPostsByUsername(username));
    }

    // Accepts JSON post
    @PostMapping(consumes = {"application/json"})
    public ResponseEntity<PostDTO> createPostJson(@RequestBody PostDTO dto) {
        return ResponseEntity.ok(postService.createPost(dto, null));
    }

    // Accepts Multipart upload
    @PostMapping(consumes = {"multipart/form-data"})
    public ResponseEntity<PostDTO> createPostMultipart(@RequestParam(value = "file", required = false) MultipartFile file,
                                                       @RequestParam(value = "caption", required = false) String caption,
                                                       @RequestParam(value = "location", required = false) String location,
                                                       @RequestParam(value = "image", required = false) String image,
                                                       @RequestParam(value = "hashtags", required = false) List<String> hashtags) {
        PostDTO dto = PostDTO.builder()
                .caption(caption)
                .location(location)
                .image(image)
                .hashtags(hashtags != null ? hashtags : new ArrayList<>())
                .build();
        return ResponseEntity.ok(postService.createPost(dto, file));
    }

    // Toggle like (matches frontend PATCH /posts/{id} and POST /posts/{id}/like)
    @PatchMapping("/{id}")
    public ResponseEntity<PostDTO> patchPost(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        return ResponseEntity.ok(postService.toggleLike(id));
    }

    @PostMapping("/{id}/like")
    public ResponseEntity<PostDTO> toggleLike(@PathVariable Long id) {
        return ResponseEntity.ok(postService.toggleLike(id));
    }

    // Toggle save / bookmark
    @PostMapping("/{id}/save")
    public ResponseEntity<Map<String, Boolean>> toggleSave(@PathVariable Long id) {
        boolean saved = postService.toggleSave(id);
        return ResponseEntity.ok(Map.of("saved", saved));
    }

    // Comments
    @PostMapping("/{id}/comments")
    public ResponseEntity<CommentDTO> addComment(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String text = body.getOrDefault("text", body.getOrDefault("comment", ""));
        return ResponseEntity.ok(postService.addComment(id, text));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> deletePost(@PathVariable Long id) {
        postService.deletePost(id);
        return ResponseEntity.ok(Map.of("message", "Post deleted successfully"));
    }
}
