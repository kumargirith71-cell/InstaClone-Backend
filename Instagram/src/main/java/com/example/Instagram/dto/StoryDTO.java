package com.example.Instagram.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoryDTO {
    private String id;
    private String username;
    private String profilePic;
    private String image;
    private String time;
    @Builder.Default
    private Boolean isViewed = false;
}
