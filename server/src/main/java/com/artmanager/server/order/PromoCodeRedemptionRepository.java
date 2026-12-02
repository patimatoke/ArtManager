package com.artmanager.server.order;
import org.springframework.data.jpa.repository.JpaRepository;
public interface PromoCodeRedemptionRepository extends JpaRepository<PromoCodeRedemption,Long>{
 boolean existsByPromoCode_IdAndClient_Id(Long promoCodeId,Long clientId);
}