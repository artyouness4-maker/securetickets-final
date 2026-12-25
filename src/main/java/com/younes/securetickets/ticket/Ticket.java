package com.younes.securetickets.ticket;

import com.younes.securetickets.user.UserAccount;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String title;
    private String description;
    @Enumerated(EnumType.STRING)
    private TicketStatus status;
    @Enumerated(EnumType.STRING)
    private TicketPriority priority;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private UserAccount owner;
    @ManyToOne(fetch = FetchType.LAZY)
    private UserAccount assignee;
    private Instant createdAt;
    private Instant updatedAt;
    @Version // deux agents modifient en meme temps : le second recoit une erreur 409
    private long version;

    protected Ticket() {
        // requis par JPA
    }

    public Ticket(String title, String description, TicketPriority priority, UserAccount owner) {
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.owner = owner;
        this.status = TicketStatus.OPEN;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    public UUID getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public TicketStatus getStatus() { return status; }
    public TicketPriority getPriority() { return priority; }
    public UserAccount getOwner() { return owner; }
    public UserAccount getAssignee() { return assignee; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setStatus(TicketStatus status) {
        this.status = status;
        this.updatedAt = Instant.now();
    }

    public void setAssignee(UserAccount assignee) {
        this.assignee = assignee;
        this.updatedAt = Instant.now();
    }
}
