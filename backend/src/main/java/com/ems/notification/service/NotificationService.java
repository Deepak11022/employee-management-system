package com.ems.notification.service;

import com.ems.auth.repository.UserRepository;
import com.ems.common.exception.ResourceNotFoundException;
import com.ems.common.response.PageResponse;
import com.ems.notification.dto.NotificationDto;
import com.ems.notification.entity.Notification;
import com.ems.notification.entity.NotificationType;
import com.ems.notification.repository.NotificationRepository;
import com.ems.security.CurrentUserService;
import com.ems.security.Role;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final List<NotificationSender> senders;

    public NotificationService(NotificationRepository notificationRepository,
                               UserRepository userRepository,
                               CurrentUserService currentUserService,
                               List<NotificationSender> senders) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.senders = senders;
    }

    @Transactional
    public void notify(Long recipientUserId, NotificationType type, String title, String message,
                       String entityType, Long entityId) {
        if (recipientUserId == null) return;
        Notification notification = new Notification();
        notification.setRecipientUserId(recipientUserId);
        notification.setType(type == null ? NotificationType.SYSTEM : type);
        notification.setTitle(truncate(title, 200));
        notification.setMessage(truncate(message, 2000));
        notification.setEntityType(entityType);
        notification.setEntityId(entityId);
        Notification saved = notificationRepository.save(notification);
        for (NotificationSender sender : senders) {
            try {
                sender.send(saved);
            } catch (RuntimeException ignored) {
                // delivery failure must not break the business transaction; in-app copy remains
            }
        }
    }

    @Transactional
    public void notifyRole(Role role, NotificationType type, String title, String message,
                           String entityType, Long entityId) {
        userRepository.findByRoleAndEnabled(role, true)
                .forEach(u -> notify(u.getId(), type, title, message, entityType, entityId));
    }

    @Transactional
    public void notifyAdminsAndHr(NotificationType type, String title, String message,
                                  String entityType, Long entityId) {
        notifyRole(Role.ADMIN, type, title, message, entityType, entityId);
        notifyRole(Role.HR, type, title, message, entityType, entityId);
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationDto> myNotifications(boolean unreadOnly, Pageable pageable) {
        Long userId = currentUserService.currentUserId();
        var page = unreadOnly
                ? notificationRepository.findByRecipientUserIdAndRead(userId, false, pageable)
                : notificationRepository.findByRecipientUserIdOrderByCreatedAtDesc(userId, pageable);
        return PageResponse.from(page.map(NotificationDto::from), pageable.getSort().toString());
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> recentForCurrentUser(int limit) {
        Long userId = currentUserService.currentUserId();
        return notificationRepository.findTop5ByRecipientUserIdOrderByCreatedAtDesc(userId).stream()
                .map(NotificationDto::from).toList();
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> unreadForCurrentUser() {
        Long userId = currentUserService.currentUserId();
        return notificationRepository.findByRecipientUserIdAndReadFalseOrderByCreatedAtDesc(userId).stream()
                .map(NotificationDto::from).toList();
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return notificationRepository.countByRecipientUserIdAndReadFalse(currentUserService.currentUserId());
    }

    @Transactional
    public void markRead(Long id) {
        Notification notification = notificationRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Notification", id));
        Long userId = currentUserService.currentUserId();
        if (!notification.getRecipientUserId().equals(userId)) {
            throw new com.ems.common.exception.ForbiddenOperationException("Not your notification");
        }
        notification.setRead(true);
        notificationRepository.save(notification);
    }

    @Transactional
    public void markAllRead() {
        Long userId = currentUserService.currentUserId();
        var unread = notificationRepository.findByRecipientUserIdAndReadFalseOrderByCreatedAtDesc(userId);
        unread.forEach(n -> n.setRead(true));
        notificationRepository.saveAll(unread);
    }

    private static String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max);
    }
}
