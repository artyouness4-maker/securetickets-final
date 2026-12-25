package com.younes.securetickets.ticket;

import com.younes.securetickets.user.UserAccount;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

/** Ce qui entre et sort de l'API. Les entites (avec le hash du mot de passe) ne sortent jamais. */
public final class TicketDtos {

    private TicketDtos() {}

    public record CreateTicket(@NotBlank @Size(max = 120) String title,
                               @NotBlank @Size(max = 5000) String description,
                               @NotNull TicketPriority priority) {}

    public record ChangeStatus(@NotNull TicketStatus status) {}

    public record CreateComment(@NotBlank @Size(max = 2000) String body, Boolean internal) {}

    public record TicketView(UUID id, String title, String description, TicketStatus status,
                             TicketPriority priority, String owner, String assignee,
                             Instant createdAt, Instant updatedAt) {
        static TicketView of(Ticket ticket) {
            UserAccount assignee = ticket.getAssignee();
            return new TicketView(ticket.getId(), ticket.getTitle(), ticket.getDescription(), ticket.getStatus(),
                    ticket.getPriority(), ticket.getOwner().getEmail(),
                    assignee == null ? null : assignee.getEmail(),
                    ticket.getCreatedAt(), ticket.getUpdatedAt());
        }
    }

    public record CommentView(UUID id, String author, String body, boolean internal, Instant createdAt) {
        static CommentView of(Comment comment) {
            return new CommentView(comment.getId(), comment.getAuthor().getEmail(), comment.getBody(),
                    comment.isInternal(), comment.getCreatedAt());
        }
    }
}
