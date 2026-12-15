package com.example.Instagram.repository;

import com.example.Instagram.model.Comment;
import com.example.Instagram.model.Post;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CommentRepository extends JpaRepository<Comment, Long> {
    List<Comment> findByPostOrderByCreatedAtAsc(Post post);
    List<Comment> findByPostIdOrderByCreatedAtAsc(Long postId);

    @Query("SELECT c FROM Comment c JOIN FETCH c.user WHERE c.post.id IN :postIds ORDER BY c.createdAt ASC")
    List<Comment> findByPostIdsWithUserOrderByCreatedAtAsc(@Param("postIds") List<Long> postIds);
}
