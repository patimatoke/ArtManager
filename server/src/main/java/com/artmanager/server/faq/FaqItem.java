package com.artmanager.server.faq;

import com.artmanager.server.user.AppUser;
import jakarta.persistence.*;

@Entity
@Table(name = "faq_items", indexes = @Index(name = "idx_faq_artist_active_sort", columnList = "artist_id, active, sort_order"))
public class FaqItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "artist_id", nullable = false)
    private AppUser artist;

    @Column(nullable = false, length = 180)
    private String question;

    @Column(nullable = false, length = 5000)
    private String answer;

    @Column(nullable = false, length = 40)
    private String category;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder = 0;

    @Column(nullable = false)
    private boolean active = true;

    protected FaqItem() {}

    public FaqItem(AppUser artist, String question, String answer, String category, Integer sortOrder, boolean active) {
        this.artist = artist; this.question = question; this.answer = answer;
        this.category = category; this.sortOrder = sortOrder == null ? 0 : sortOrder; this.active = active;
    }

    public Long getId() { return id; }
    public AppUser getArtist() { return artist; }
    public String getQuestion() { return question; }
    public String getAnswer() { return answer; }
    public String getCategory() { return category; }
    public Integer getSortOrder() { return sortOrder; }
    public boolean isActive() { return active; }
    public void setQuestion(String value) { question = value; }
    public void setAnswer(String value) { answer = value; }
    public void setCategory(String value) { category = value; }
    public void setSortOrder(Integer value) { sortOrder = value == null ? 0 : value; }
    public void setActive(boolean value) { active = value; }
}
