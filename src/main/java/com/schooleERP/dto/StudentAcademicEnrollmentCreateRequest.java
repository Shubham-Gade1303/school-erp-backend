package com.schooleERP.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
public class StudentAcademicEnrollmentCreateRequest {

    // ID of the existing student.
    @NotNull(message = "Student ID is required")
    @Positive(message = "Student ID must be greater than zero")
    private Long studentId;

    // Identifies the academic year, standard, and section.
    @NotNull(message = "Class section ID is required")
    @Positive(message = "Class section ID must be greater than zero")
    private Long classSectionId;

    // First date this enrollment applies.
    @NotNull(message = "Enrollment date is required")
    private LocalDate enrollmentDate;

    // Optional information about this enrollment.
    @Size(
            max = 500,
            message = "Remarks must not exceed 500 characters"
    )
    private String remarks;
}