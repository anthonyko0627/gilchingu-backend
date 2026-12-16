package com.gilchingu.member;

import java.time.LocalDateTime;

import org.hibernate.annotations.CreationTimestamp;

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

    public static final String ROLE_MEMBER = "MEMBER";
    public static final String ROLE_ADMIN = "ADMIN";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "member_id")
    private Long id;

    @Column(name = "google_sub", nullable = false, length = 64, unique = true)
    private String googleSub;

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, length = 100, unique = true)
    private String email;

    /** MEMBER / ADMIN */
    @Column(nullable = false, length = 10)
    private String role;

    /** WHEELCHAIR / STROLLER / SENIOR / ETC (온보딩에서 고른 이동 방식) */
    @Column(length = 20)
    private String mobility;

    @Column(nullable = false)
    private Boolean notify;

    /** NORMAL / LARGE / XLARGE */
    @Column(name = "font_size", nullable = false, length = 10)
    private String fontSize;

    @Column(name = "terms_agreed_at", nullable = false)
    private LocalDateTime termsAgreedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Member() {
    }

    /** 첫 로그인 때 약관에 동의하면 만든다. */
    public static Member join(String googleSub, String name, String email, boolean admin, boolean notify) {
        Member m = new Member();
        m.googleSub = googleSub;
        m.name = truncate(name == null || name.isBlank() ? email : name, 50);
        m.email = email;
        m.role = admin ? ROLE_ADMIN : ROLE_MEMBER;
        m.notify = notify;
        m.fontSize = FontSize.NORMAL.name();
        m.termsAgreedAt = LocalDateTime.now();
        return m;
    }

    /** 로그인할 때마다 구글 프로필과 관리자 여부를 최신으로 맞춘다. */
    public void refreshProfile(String name, String email, boolean admin) {
        if (name != null && !name.isBlank()) {
            this.name = truncate(name, 50);
        }
        if (email != null && !email.isBlank()) {
            this.email = email;
        }
        if (admin) {
            this.role = ROLE_ADMIN;
        }
    }

    public void changeSettings(FontSize fontSize, Boolean notify, Mobility mobility) {
        if (fontSize != null) {
            this.fontSize = fontSize.name();
        }
        if (notify != null) {
            this.notify = notify;
        }
        if (mobility != null) {
            this.mobility = mobility.name();
        }
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(role);
    }

    private static String truncate(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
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

    public String getMobility() {
        return mobility;
    }

    public Boolean getNotify() {
        return notify;
    }

    public String getFontSize() {
        return fontSize;
    }

    public LocalDateTime getTermsAgreedAt() {
        return termsAgreedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
