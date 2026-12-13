package com.ems.notification.service;

import com.ems.notification.entity.Notification;
import org.springframework.stereotype.Component;

/** Default sender: in-app notifications are persisted by {@link NotificationService}; this is a no-op passthrough hook. */
@Component
public class InAppNotificationSender implements NotificationSender {

    @Override
    public void send(Notification notification) {
        // In-app copy already persisted; hook for side effects.
    }

    @Override
    public String channel() { return "in-app"; }
}
