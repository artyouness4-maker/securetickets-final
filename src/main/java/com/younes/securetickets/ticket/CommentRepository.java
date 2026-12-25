package com.younes.securetickets.ticket;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    @EntityGraph(attributePaths = "author")
    List<Comment> findByTicketIdOrderByCreatedAt(UUID ticketId);

    @EntityGraph(attributePaths = "author")
    List<Comment> findByTicketIdAndInternalFalseOrderByCreatedAt(UUID ticketId);
}
