package com.example.Instagram.repository;

import com.example.Instagram.model.Post;
import com.example.Instagram.model.User;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface PostRepository extends JpaRepository<Post, Long> {

    @Query("SELECT DISTINCT p FROM Post p JOIN FETCH p.user LEFT JOIN FETCH p.hashtags ORDER BY p.createdAt DESC")
    List<Post> findAllByOrderByCreatedAtDesc();

    @Query("SELECT DISTINCT p FROM Post p JOIN FETCH p.user LEFT JOIN FETCH p.hashtags WHERE p.user = :user ORDER BY p.createdAt DESC")
    List<Post> findByUserOrderByCreatedAtDesc(@Param("user") User user);

    @Query("SELECT DISTINCT p FROM Post p JOIN FETCH p.user LEFT JOIN FETCH p.hashtags WHERE p.user.username = :username ORDER BY p.createdAt DESC")
    List<Post> findByUserUsernameOrderByCreatedAtDesc(@Param("username") String username);

    @Override
    @EntityGraph(attributePaths = {"user", "hashtags"})
    Optional<Post> findById(Long id);

    @Query("SELECT p.id FROM Post p JOIN p.likedByUsers u WHERE u.id = :userId AND p.id IN :postIds")
    Set<Long> findLikedPostIdsByUserAndPostIds(@Param("userId") Long userId, @Param("postIds") List<Long> postIds);

    @Query("SELECT sp.id FROM User u JOIN u.savedPosts sp WHERE u.id = :userId AND sp.id IN :postIds")
    Set<Long> findSavedPostIdsByUserAndPostIds(@Param("userId") Long userId, @Param("postIds") List<Long> postIds);

    @Modifying
    @Query(value = "DELETE FROM user_saved_posts WHERE post_id = :postId", nativeQuery = true)
    void deleteSavedReferencesByPostId(@Param("postId") Long postId);
}
