package com.pm.urlshortner.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "click_events")
public class ClickEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "short_code", nullable = false, length = 16)
    private String shortCode;

    @Column(name = "clicked_at", nullable = false, updatable = false)
    private Instant clickedAt;

    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    @Column(name = "user_agent", columnDefinition = "TEXT")
    private String userAgent;

    @Column(name = "referer", columnDefinition = "TEXT")
    private String referer;

    protected ClickEvent() {
        // Required by JPA
    }

    public ClickEvent(String shortCode, String ipHash, String userAgent, String referer) {
        this.shortCode = shortCode;
        this.clickedAt = Instant.now();
        this.ipHash = ipHash;
        this.userAgent = userAgent;
        this.referer = referer;
    }

    public Long getId() { return id; }
    public String getShortCode() { return shortCode; }
    public Instant getClickedAt() { return clickedAt; }
    public String getIpHash() { return ipHash; }
    public String getUserAgent() { return userAgent; }
    public String getReferer() { return referer; }
}
