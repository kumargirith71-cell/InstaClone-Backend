package com.example.Instagram.service;

import com.example.Instagram.model.Notification;
import com.example.Instagram.model.User;
import com.example.Instagram.repository.NotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final AuthService authService;

    public List<Notification> getMyNotifications() {
        User currentUser = authService.getCurrentAuthenticatedUser();
        if (currentUser == null) return List.of();
        return notificationRepository.findByRecipientOrderByCreatedAtDesc(currentUser);
    }
}
