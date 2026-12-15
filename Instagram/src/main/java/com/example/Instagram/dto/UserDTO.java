package com.example.Instagram.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserDTO {
    private String id;
    private String username;
    private String name;
    private String email;
    private String profilePic;
    private String bio;
    private String website;
    private Integer postsCount;
    private Integer followersCount;
    private Integer followingCount;
    private String subtitle;
    @Builder.Default
    private Boolean isFollowing = false;
    private String token;
}
