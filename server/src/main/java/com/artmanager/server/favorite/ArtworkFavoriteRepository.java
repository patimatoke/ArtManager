package com.artmanager.server.favorite;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArtworkFavoriteRepository extends JpaRepository<ArtworkFavorite, Long> {
    List<ArtworkFavorite> findAllByClient_IdOrderByCreatedAtDesc(Long clientId);
    Optional<ArtworkFavorite> findByClient_IdAndArtwork_Id(Long clientId, Long artworkId);
}
