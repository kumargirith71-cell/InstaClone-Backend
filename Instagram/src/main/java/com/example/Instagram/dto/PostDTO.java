package com.example.Instagram.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PostDTO {
    private String id;
    private String userId;
    private String username;
    private String profilePic;
    private String image;
    private String caption;
    private String location;
    private Integer likes;
    private Integer comments;
    @Builder.Default
    private List<CommentDTO> commentsList = new ArrayList<>();
    private String timestamp;
    @Builder.Default
    private List<String> hashtags = new ArrayList<>();
    @Builder.Default
    private Boolean isLiked = false;
    @Builder.Default
    private Boolean isSaved = false;
}
