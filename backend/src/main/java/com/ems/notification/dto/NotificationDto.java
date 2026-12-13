package com.ems.notification.dto;

import com.ems.notification.entity.NotificationType;

import java.time.Instant;

public record NotificationDto(
        Long id,
        String type,
        String title,
        String message,
        boolean read,
        String entityType,
        Long entityId,
        Instant createdAt
) {

    public static NotificationDto from(com.ems.notification.entity.Notification n) {
        return new NotificationDto(
                n.getId(),
                n.getType().name(),
                n.getTitle(),
                n.getMessage(),
                n.isRead(),
                n.getEntityType(),
                n.getEntityId(),
                n.getCreatedAt()
        );
    }
}
