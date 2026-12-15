package com.example.Instagram.repository;

import com.example.Instagram.model.User;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsername(String username);
    Optional<User> findByEmail(String email);
    Boolean existsByUsername(String username);
    Boolean existsByEmail(String email);
    List<User> findByUsernameContainingIgnoreCaseOrNameContainingIgnoreCase(String username, String name);

    @Query("SELECT u FROM User u WHERE (:excludeUserId IS NULL OR u.id <> :excludeUserId) ORDER BY u.followersCount DESC, u.id DESC")
    List<User> findSuggestedUsers(@Param("excludeUserId") Long excludeUserId, Pageable pageable);

    @Query("SELECT u.id FROM User u JOIN u.followers f WHERE f.id = :currentUserId")
    Set<Long> findFollowingUserIds(@Param("currentUserId") Long currentUserId);
}
