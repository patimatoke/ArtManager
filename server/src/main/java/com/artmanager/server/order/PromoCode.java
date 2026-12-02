package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

@Entity
@Table(name="promo_codes", uniqueConstraints=@UniqueConstraint(columnNames={"artist_id","code"}))
public class PromoCode {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="artist_id",nullable=false) private AppUser artist;
 @Column(nullable=false,length=32) private String code;
 @Column(nullable=false) private Integer discountPercent;
 private LocalDate startsAt;
 private LocalDate endsAt;
 private Integer maxUses;
 @Column(nullable=false) private int usedCount=0;
 @Column(nullable=false) private boolean active=true;
 @Column(nullable=false,updatable=false) private Instant createdAt;
 @Version private long version;
 protected PromoCode(){}
 public PromoCode(AppUser artist,String code,Integer discountPercent,LocalDate startsAt,LocalDate endsAt,Integer maxUses){this.artist=artist;this.code=normalize(code);this.discountPercent=discountPercent;this.startsAt=startsAt;this.endsAt=endsAt;this.maxUses=maxUses;}
 @PrePersist void onCreate(){createdAt=Instant.now();}
 public static String normalize(String value){return value==null?"":value.trim().toUpperCase(java.util.Locale.ROOT);}
 public Long getId(){return id;} public AppUser getArtist(){return artist;} public String getCode(){return code;} public Integer getDiscountPercent(){return discountPercent;} public LocalDate getStartsAt(){return startsAt;} public LocalDate getEndsAt(){return endsAt;} public Integer getMaxUses(){return maxUses;} public int getUsedCount(){return usedCount;} public boolean isActive(){return active;} public Instant getCreatedAt(){return createdAt;}
 public boolean isAvailable(){LocalDate today=LocalDate.now(ZoneOffset.UTC);return active&&(startsAt==null||!today.isBefore(startsAt))&&(endsAt==null||!today.isAfter(endsAt))&&(maxUses==null||usedCount<maxUses);}
 public void update(String code,Integer percent,LocalDate starts,LocalDate ends,Integer limit){this.code=normalize(code);this.discountPercent=percent;this.startsAt=starts;this.endsAt=ends;this.maxUses=limit;}
 public void recordUse(){if(!isAvailable())throw new IllegalStateException("Promo code is no longer available.");usedCount++;}
 public void deactivate(){active=false;}
}