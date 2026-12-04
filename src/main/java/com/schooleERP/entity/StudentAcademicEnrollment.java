package com.schooleERP.entity;

import com.schooleERP.enums.EnrollmentStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
        name = "student_academic_enrollments",
        indexes = {@Index(name = "idx_enrollment_student_start", columnList = "student_id, enrollment_date")})
@Getter
@Setter
@NoArgsConstructor
public class StudentAcademicEnrollment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    // The permanent student record.
    // One student can have multiple academic enrollments.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    // Identifies the academic year, standard and section.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_section_id", nullable = false)
    private ClassSection classSection;

    // First date this enrollment applies.
    @Column(name = "enrollment_date", nullable = false)
    private LocalDate enrollmentDate;

    // First date this enrollment no longer applies.
    // Null means the enrollment has not been closed.
    @Column(name = "end_date")
    private LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "enrollment_status", nullable = false, length = 30)
    private EnrollmentStatus enrollmentStatus = EnrollmentStatus.ENROLLED;

    @Column(name = "remarks", length = 500)
    private String remarks;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Managed automatically by JPA.
    // Detects conflicting updates to this enrollment record.
    @Version
    @Column(
            name = "version",
            nullable = false
    )
    private Long version;

    @PrePersist
    protected void onCreate() {

        Instant now = Instant.now();

        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {

        updatedAt = Instant.now();
    }
}