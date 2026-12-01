package com.artmanager.server.order;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "order_chat_attachments")
public class OrderChatAttachment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private CommissionOrder order;
    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "uploaded_by_id", nullable = false)
    private AppUser uploadedBy;
    @Column(nullable = false, length = 255)
    private String originalFilename;
    @Column(nullable = false, unique = true, length = 80)
    private String storedFilename;
    @Column(nullable = false, length = 100)
    private String contentType;
    @Column(nullable = false)
    private long sizeBytes;
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    protected OrderChatAttachment() {}
    public OrderChatAttachment(CommissionOrder order, AppUser uploadedBy, String originalFilename,
                               String storedFilename, String contentType, long sizeBytes) {
        this.order=order; this.uploadedBy=uploadedBy; this.originalFilename=originalFilename;
        this.storedFilename=storedFilename; this.contentType=contentType; this.sizeBytes=sizeBytes;
    }
    @PrePersist void onCreate() { createdAt=Instant.now(); }
    public Long getId() { return id; }
    public CommissionOrder getOrder() { return order; }
    public AppUser getUploadedBy() { return uploadedBy; }
    public String getOriginalFilename() { return originalFilename; }
    public String getStoredFilename() { return storedFilename; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public Instant getCreatedAt() { return createdAt; }
}
