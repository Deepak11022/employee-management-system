package com.ems.notification.service;

import com.ems.notification.entity.Notification;

/**
 * Extensible notification delivery SPI. The in-app recipient copy is always written;
 * additional senders (email, SMS, Slack, ...) can be registered as Spring beans and will
 * receive the same event. Future email implementation plugs in here without touching callers.
 */
public interface NotificationSender {

    void send(Notification notification);

    /** Human-readable channel name, e.g. "in-app", "email". */
    String channel();
}
