package com.artmanager.server.order;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PriceItemRepository extends JpaRepository<PriceItem,Long>{
 List<PriceItem> findAllByActiveTrueOrderByCreatedAtDesc();
 List<PriceItem> findAllByArtist_IdAndActiveTrueOrderByCreatedAtDesc(Long artistId);
 Optional<PriceItem> findByIdAndArtist_IdAndActiveTrue(Long id,Long artistId);
 Optional<PriceItem> findByIdAndActiveTrue(Long id);
}