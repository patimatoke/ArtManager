package com.artmanager.server.review;

import com.artmanager.server.order.CommissionOrder;
import com.artmanager.server.order.OrderRepository;
import com.artmanager.server.order.OrderStatus;
import com.artmanager.server.user.AppUser;
import com.artmanager.server.user.UserRepository;
import com.artmanager.server.user.UserRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/orders/{orderId}/review")
public class ReviewController {
    private final ArtistReviewRepository reviews;
    private final OrderRepository orders;
    private final UserRepository users;
    public ReviewController(ArtistReviewRepository reviews, OrderRepository orders, UserRepository users) {
        this.reviews=reviews; this.orders=orders; this.users=users;
    }
    public record ReviewRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max=1500) String comment) {}
    public record ReviewStatus(boolean reviewed, Integer rating, String comment) {}
    public record ReviewResponse(Long id, Long orderId, Long artistId, String artistName,
        String clientName, String orderTitle, Integer rating, String comment, Instant createdAt) {
        static ReviewResponse from(ArtistReview r) {
            return new ReviewResponse(r.getId(), r.getOrder().getId(), r.getArtist().getId(),
                r.getArtist().getDisplayName(), r.getClient().getDisplayName(), r.getOrder().getTitle(),
                r.getRating(), r.getComment(), r.getCreatedAt());
        }
    }
    @GetMapping
    public ReviewStatus get(@PathVariable Long orderId, Authentication auth) {
        AppUser user=currentUser(auth);
        CommissionOrder order=findOrder(orderId);
        if (!order.getClient().getId().equals(user.getId()))
            throw new AccessDeniedException("Only the order client can view its review.");
        return reviews.findByOrder_Id(orderId)
            .map(r -> new ReviewStatus(true, r.getRating(), r.getComment()))
            .orElseGet(() -> new ReviewStatus(false, null, null));
    }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReviewResponse create(@PathVariable Long orderId, @Valid @RequestBody ReviewRequest request,
                                 Authentication auth) {
        AppUser client=currentUser(auth);
        if (client.getRole()!=UserRole.CLIENT) throw new AccessDeniedException("Only clients can review artists.");
        CommissionOrder order=findOrder(orderId);
        if (!order.getClient().getId().equals(client.getId()))
            throw new AccessDeniedException("You can only review your own orders.");
        if (order.getStatus()!=OrderStatus.COMPLETED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only completed orders can be reviewed.");
        if (order.getArtist()==null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order has no assigned artist.");
        if (reviews.findByOrder_Id(orderId).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order has already been reviewed.");
        ArtistReview review=new ArtistReview(order, order.getArtist(), client, request.rating(),
            request.comment()==null ? null : request.comment().trim());
        return ReviewResponse.from(reviews.save(review));
    }
    private AppUser currentUser(Authentication auth) {
        return users.findByEmailIgnoreCase(auth.getName())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }
    private CommissionOrder findOrder(Long id) {
        return orders.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found."));
    }
}
