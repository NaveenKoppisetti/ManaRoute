package com.manaroute.driver;

import java.time.Instant;
import java.util.Objects;

import com.manaroute.user.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "driver_profiles")
public class DriverProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserAccount user;

    @Enumerated(EnumType.STRING)
    @Column(name = "approval_status", nullable = false, length = 16)
    private ApprovalStatus approvalStatus;

    @Column(name = "is_available", nullable = false)
    private boolean available;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approved_by_user_id")
    private UserAccount approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    @Column(name = "revision", nullable = false)
    private long revision;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DriverProfile() {
    }

    public DriverProfile(UserAccount user, ApprovalStatus approvalStatus, boolean available,
                         UserAccount approvedBy, Instant approvedAt) {
        this.user = Objects.requireNonNull(user);
        this.approvalStatus = Objects.requireNonNull(approvalStatus);
        this.available = available;
        this.approvedBy = approvedBy;
        this.approvedAt = approvedAt;
    }

    public Long getId() {
        return id;
    }

    public UserAccount getUser() {
        return user;
    }

    public ApprovalStatus getApprovalStatus() {
        return approvalStatus;
    }

    public boolean isAvailable() {
        return available;
    }

    public UserAccount getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }

    public long getRevision() {
        return revision;
    }

    /** Apply an availability change to a profile locked by the owning transaction. */
    void changeAvailability(boolean available) {
        if (available && approvalStatus != ApprovalStatus.APPROVED) {
            throw new IllegalStateException("Only approved drivers can become available.");
        }
        if (this.available != available) {
            revision = Math.incrementExact(revision);
            this.available = available;
        }
    }

    boolean permitsApprovalChange(ApprovalStatus requested) {
        return switch (approvalStatus) {
            case PENDING -> requested == ApprovalStatus.APPROVED || requested == ApprovalStatus.REJECTED;
            case APPROVED -> requested == ApprovalStatus.SUSPENDED;
            case REJECTED, SUSPENDED -> requested == ApprovalStatus.APPROVED;
        };
    }

    /** Apply an effective, validated administrator decision to the locked profile. */
    void applyApproval(ApprovalStatus requested, UserAccount administrator, Instant now) {
        revision = Math.incrementExact(revision);
        approvalStatus = requested;
        available = false;
        boolean approved = requested == ApprovalStatus.APPROVED;
        approvedBy = approved ? administrator : null;
        approvedAt = approved ? now : null;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
