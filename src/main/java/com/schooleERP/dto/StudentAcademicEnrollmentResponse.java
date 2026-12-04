package com.schooleERP.dto;

import com.schooleERP.enums.EnrollmentStatus;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StudentAcademicEnrollmentResponse {

    // ID of this enrollment record.
    private Long id;

    // Permanent student details.
    private Long studentId;

    private String admissionNumber;

    private String studentName;

    // Academic year associated with this enrollment.
    private Long academicYearId;

    private String academicYear;

    // Standard associated with this enrollment.
    private Long standardId;

    private String standardName;

    // Class section associated with this enrollment.
    private Long classSectionId;

    private String sectionName;

    // First date this enrollment applies.
    private LocalDate enrollmentDate;

    // First date this enrollment no longer applies.
    // Null means the enrollment has not been closed.
    private LocalDate endDate;

    // Status of this particular enrollment.
    private EnrollmentStatus enrollmentStatus;

    private String remarks;

    // Record creation and last update timestamps.
    private Instant createdAt;

    private Instant updatedAt;

    // Revision number copied from the enrollment entity.
    private Long version;
}