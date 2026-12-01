package com.artmanager.server.gallery;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GalleryArtworkRepository extends JpaRepository<GalleryArtwork, Long> {
    List<GalleryArtwork> findAllByOrderByCreatedAtDesc();
    List<GalleryArtwork> findAllByArtist_IdOrderByCreatedAtDesc(Long artistId);
    List<GalleryArtwork> findAllByArtist_IdAndPublicVisibleTrueOrderByFeaturedDescDisplayOrderAscCreatedAtDesc(Long artistId);
    Optional<GalleryArtwork> findByIdAndArtist_Id(Long id, Long artistId);
}
