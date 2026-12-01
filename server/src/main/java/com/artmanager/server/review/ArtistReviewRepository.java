package com.artmanager.server.review;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArtistReviewRepository extends JpaRepository<ArtistReview, Long> {
    Optional<ArtistReview> findByOrder_Id(Long orderId);
    List<ArtistReview> findAllByArtist_IdOrderByCreatedAtDesc(Long artistId);
}
