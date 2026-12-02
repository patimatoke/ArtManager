package com.artmanager.server.order;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PromoCodeRepository extends JpaRepository<PromoCode,Long>{
 List<PromoCode> findAllByArtist_IdOrderByCreatedAtDesc(Long artistId);
 Optional<PromoCode> findByArtist_IdAndCodeIgnoreCase(Long artistId,String code);
 Optional<PromoCode> findByIdAndArtist_Id(Long id,Long artistId);
}