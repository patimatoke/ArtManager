package com.artmanager.server.order;
import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
@Entity @Table(name="price_items")
public class PriceItem {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="artist_id") private AppUser artist;
 @Column(nullable=false,length=120) private String title;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=32) private OrderType orderType;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private BackgroundType backgroundType;
 @Column(nullable=false,precision=10,scale=2) private BigDecimal price;
 @Column(length=500) private String description;
 @Column(nullable=false) private boolean active=true;
 @Column(nullable=false,updatable=false) private Instant createdAt;
 protected PriceItem(){}
 public PriceItem(AppUser artist,String title,OrderType orderType,BackgroundType backgroundType,BigDecimal price,String description){this.artist=artist;this.title=title;this.orderType=orderType;this.backgroundType=backgroundType;this.price=price;this.description=description;}
 @PrePersist void onCreate(){createdAt=Instant.now();}
 public Long getId(){return id;} public AppUser getArtist(){return artist;} public String getTitle(){return title;} public OrderType getOrderType(){return orderType;} public BackgroundType getBackgroundType(){return backgroundType;} public BigDecimal getPrice(){return price;} public String getDescription(){return description;} public boolean isActive(){return active;}
 public void update(String title,OrderType orderType,BackgroundType backgroundType,BigDecimal price,String description){this.title=title;this.orderType=orderType;this.backgroundType=backgroundType;this.price=price;this.description=description;}
 public void deactivate(){active=false;}
}