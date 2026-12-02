package com.artmanager.server.order;
import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneOffset;
@Entity @Table(name="price_items")
public class PriceItem {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="artist_id") private AppUser artist;
 @Column(nullable=false,length=120) private String title;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=32) private OrderType orderType;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private BackgroundType backgroundType;
 @Column(nullable=false,precision=10,scale=2) private BigDecimal price;
 @Column(length=500) private String description;
 @Column private Integer discountPercent;
 @Column private LocalDate discountStartsAt;
 @Column private LocalDate discountEndsAt;
 @Column(nullable=false) private boolean active=true;
 @Column(nullable=false,updatable=false) private java.time.Instant createdAt;
 protected PriceItem(){}
 public PriceItem(AppUser artist,String title,OrderType orderType,BackgroundType backgroundType,BigDecimal price,String description,Integer discountPercent,LocalDate discountStartsAt,LocalDate discountEndsAt){this.artist=artist;this.title=title;this.orderType=orderType;this.backgroundType=backgroundType;this.price=price;this.description=description;setDiscount(discountPercent,discountStartsAt,discountEndsAt);}
 @PrePersist void onCreate(){createdAt=java.time.Instant.now();}
 public Long getId(){return id;} public AppUser getArtist(){return artist;} public String getTitle(){return title;} public OrderType getOrderType(){return orderType;} public BackgroundType getBackgroundType(){return backgroundType;} public BigDecimal getPrice(){return price;} public String getDescription(){return description;} public boolean isActive(){return active;}
 public Integer getDiscountPercent(){return discountPercent;} public LocalDate getDiscountStartsAt(){return discountStartsAt;} public LocalDate getDiscountEndsAt(){return discountEndsAt;}
 public boolean isDiscountActive(){if(discountPercent==null)return false;LocalDate today=LocalDate.now(ZoneOffset.UTC);return (discountStartsAt==null||!today.isBefore(discountStartsAt))&&(discountEndsAt==null||!today.isAfter(discountEndsAt));}
 public BigDecimal getEffectivePrice(){return isDiscountActive()?price.multiply(BigDecimal.valueOf(100-discountPercent)).divide(BigDecimal.valueOf(100),2,RoundingMode.HALF_UP):price;}
 public void update(String title,OrderType orderType,BackgroundType backgroundType,BigDecimal price,String description,Integer discountPercent,LocalDate discountStartsAt,LocalDate discountEndsAt){this.title=title;this.orderType=orderType;this.backgroundType=backgroundType;this.price=price;this.description=description;setDiscount(discountPercent,discountStartsAt,discountEndsAt);}
 private void setDiscount(Integer percent,LocalDate starts,LocalDate ends){if(percent==null){this.discountPercent=null;this.discountStartsAt=null;this.discountEndsAt=null;return;}if(percent<1||percent>90)throw new IllegalArgumentException("Discount must be between 1 and 90 percent.");if(starts!=null&&ends!=null&&ends.isBefore(starts))throw new IllegalArgumentException("Discount end date must not be before start date.");this.discountPercent=percent;this.discountStartsAt=starts;this.discountEndsAt=ends;}
 public void deactivate(){active=false;}
}