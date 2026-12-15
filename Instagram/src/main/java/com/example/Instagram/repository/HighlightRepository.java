package com.example.Instagram.repository;

import com.example.Instagram.model.Highlight;
import com.example.Instagram.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HighlightRepository extends JpaRepository<Highlight, Long> {
    List<Highlight> findByUserOrderByCreatedAtAsc(User user);
    List<Highlight> findByUserUsernameOrderByCreatedAtAsc(String username);
}
