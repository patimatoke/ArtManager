package com.artmanager.server.user;

import jakarta.persistence.*;

@Entity
@Table(name = "app_users", uniqueConstraints = @UniqueConstraint(columnNames = "email"))
public class AppUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserRole role;

    @Column(nullable = false, length = 80)
    private String displayName;

    @Column(length = 1000)
    private String bio;

    @Column(length = 200)
    private String contactInfo;

    @Column(length = 100)
    private String avatarStoredFilename;

    @Column(length = 40)
    private String avatarContentType;

    @Column(length = 120)
    private String specialization;
    @Column(length = 180)
    private String tagline;
    @Column(length = 7)
    private String accentColor = "#482b36";
    @Column(length = 100)
    private String coverStoredFilename;
    @Column(length = 40)
    private String coverContentType;

    protected AppUser() {}

    public AppUser(String email, String passwordHash, UserRole role, String displayName) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.displayName = displayName;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public UserRole getRole() { return role; }
    public String getDisplayName() { return displayName; }
    public String getBio() { return bio; }
    public String getContactInfo() { return contactInfo; }
    public String getAvatarStoredFilename() { return avatarStoredFilename; }
    public String getAvatarContentType() { return avatarContentType; }
    public String getSpecialization() { return specialization; }
    public String getTagline() { return tagline; }
    public String getAccentColor() { return accentColor == null ? "#482b36" : accentColor; }
    public String getCoverStoredFilename() { return coverStoredFilename; }
    public String getCoverContentType() { return coverContentType; }

    public void setDisplayName(String displayName) { this.displayName = displayName; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setBio(String bio) { this.bio = bio; }
    public void setContactInfo(String contactInfo) { this.contactInfo = contactInfo; }
    public void setAvatarStoredFilename(String filename) { this.avatarStoredFilename = filename; }
    public void setAvatarContentType(String contentType) { this.avatarContentType = contentType; }
    public void setSpecialization(String value) { this.specialization = value; }
    public void setTagline(String value) { this.tagline = value; }
    public void setAccentColor(String value) { this.accentColor = value; }
    public void setCoverStoredFilename(String value) { this.coverStoredFilename = value; }
    public void setCoverContentType(String value) { this.coverContentType = value; }
}
