package com.artmanager.server.favorite;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArtistClientRepository extends JpaRepository<ArtistClient, Long> {
    List<ArtistClient> findAllByArtist_IdOrderByCreatedAtDesc(Long artistId);
    Optional<ArtistClient> findByArtist_IdAndClient_Id(Long artistId, Long clientId);
    Optional<ArtistClient> findByIdAndArtist_Id(Long id, Long artistId);
}