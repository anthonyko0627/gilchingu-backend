package com.gilchingu.member;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ① 회원 (Google 로그인) */
@Entity
@Table(name = "member")
public class Member {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Long id;

    @Column(name = "google_sub")
    private String googleSub;

    private String name;

    private String email;

    /** MEMBER / ADMIN */
    private String role;

    private Boolean notify;

    /** SMALL / NORMAL / LARGE */
    @Column(name = "font_size")
    private String fontSize;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Member() {
    }

    public Long getId() {
        return id;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getRole() {
        return role;
    }

    public Boolean getNotify() {
        return notify;
    }

    public String getFontSize() {
        return fontSize;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
