package com.artmanager.server.order;
import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;
@Entity
@Table(name="promo_code_redemptions",uniqueConstraints=@UniqueConstraint(columnNames={"promo_code_id","client_id"}))
public class PromoCodeRedemption {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="promo_code_id",nullable=false) private PromoCode promoCode;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="client_id",nullable=false) private AppUser client;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="order_id",nullable=false) private CommissionOrder order;
 @Column(nullable=false,updatable=false) private Instant redeemedAt;
 protected PromoCodeRedemption(){}
 public PromoCodeRedemption(PromoCode promoCode,AppUser client,CommissionOrder order){this.promoCode=promoCode;this.client=client;this.order=order;}
 @PrePersist void onCreate(){redeemedAt=Instant.now();}
}