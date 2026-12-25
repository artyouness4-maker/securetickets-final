package com.younes.securetickets.ticket;

public enum TicketStatus {
    OPEN, IN_PROGRESS, RESOLVED, CLOSED;

    /** Un ticket ferme l'est definitivement ; les autres passages sont libres. */
    public boolean canMoveTo(TicketStatus next) {
        return this != CLOSED && this != next;
    }
}
