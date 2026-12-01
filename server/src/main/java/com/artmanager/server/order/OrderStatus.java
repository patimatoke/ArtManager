package com.artmanager.server.order;

public enum OrderStatus {
    NEW,
    ACCEPTED,
    IN_PROGRESS,
    WAITING_FOR_CLIENT,
    COMPLETED,
    CANCELLED
}