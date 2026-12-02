package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;
import java.math.BigDecimal;

@Entity
@Table(name = "commission_orders")
public class CommissionOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private AppUser client;
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "artist_id")
    private AppUser artist;
    @Column(nullable = false, length = 120)
    private String title;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private OrderType orderType;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20)
    private BackgroundType backgroundType;
    @Column(nullable = false, length = 4000)
    private String description;
    @Column(length = 2000)
    private String characterDetails;
    @Column(precision = 10, scale = 2)
    private BigDecimal agreedPrice;
    @Column(length = 120)
    private String priceTitle;
    @Column(length = 32)
    private String couponCode;
    @Column
    private Integer personalDiscountPercent;
    @Column(precision = 10, scale = 2)
    private BigDecimal personalDiscountAmount;
    @Column
    private Integer couponDiscountPercent;
    @Column(precision = 10, scale = 2)
    private BigDecimal couponDiscountAmount;
    @Column
    private java.time.LocalDate dueDate;
    @Column
    private Integer priority = 3;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32)
    private OrderStatus status = OrderStatus.NEW;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;
    protected CommissionOrder() {}
    public CommissionOrder(AppUser client, AppUser artist, String title, OrderType orderType,
            BackgroundType backgroundType, String description, String characterDetails,
            BigDecimal agreedPrice, String priceTitle) {
        this.client=client; this.artist=artist; this.title=title; this.orderType=orderType;
        this.backgroundType=backgroundType; this.description=description;
        this.characterDetails=characterDetails; this.agreedPrice=agreedPrice; this.priceTitle=priceTitle;
    }
    @PrePersist void onCreate() { Instant now=Instant.now(); createdAt=now; updatedAt=now; }
    @PreUpdate void onUpdate() { updatedAt=Instant.now(); }
    public Long getId(){return id;}
    public AppUser getClient(){return client;}
    public AppUser getArtist(){return artist;}
    public String getTitle(){return title;}
    public OrderType getOrderType(){return orderType;}
    public BackgroundType getBackgroundType(){return backgroundType;}
    public String getDescription(){return description;}
    public String getCharacterDetails(){return characterDetails;}
    public OrderStatus getStatus(){return status;}
    public BigDecimal getAgreedPrice(){return agreedPrice;}
    public String getPriceTitle(){return priceTitle;}
    public String getCouponCode(){return couponCode;}
    public Integer getCouponDiscountPercent(){return couponDiscountPercent;}
    public Integer getPersonalDiscountPercent(){return personalDiscountPercent;}
    public BigDecimal getPersonalDiscountAmount(){return personalDiscountAmount;}
    public void setPersonalDiscountDetails(Integer percent,BigDecimal amount){this.personalDiscountPercent=percent;this.personalDiscountAmount=amount;}
    public BigDecimal getCouponDiscountAmount(){return couponDiscountAmount;}
    public void setCouponDetails(String code,Integer percent,BigDecimal amount){this.couponCode=code;this.couponDiscountPercent=percent;this.couponDiscountAmount=amount;}
    public java.time.LocalDate getDueDate(){return dueDate;}
    public Integer getPriority(){return priority==null?3:priority;}
    public void setDueDate(java.time.LocalDate dueDate){this.dueDate=dueDate;}
    public void setPriority(Integer priority){this.priority=priority;}
    public Instant getCreatedAt(){return createdAt;}
    public Instant getUpdatedAt(){return updatedAt;}
    public void setStatus(OrderStatus status){this.status=status;}
}
