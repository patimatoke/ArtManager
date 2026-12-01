package com.artmanager.server.favorite;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArtistFavoriteRepository extends JpaRepository<ArtistFavorite, Long> {
    List<ArtistFavorite> findAllByClient_IdOrderByCreatedAtDesc(Long clientId);
    Optional<ArtistFavorite> findByClient_IdAndArtist_Id(Long clientId, Long artistId);
}
