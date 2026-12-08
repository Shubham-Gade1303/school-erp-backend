package com.schooleERP.controller;

import com.schooleERP.dto.StudentAcademicEnrollmentCreateRequest;
import com.schooleERP.dto.StudentAcademicEnrollmentResponse;
import com.schooleERP.service.StudentAcademicEnrollmentService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/student-academic-enrollments")
public class StudentAcademicEnrollmentController {

    private final StudentAcademicEnrollmentService enrollmentService;

    public StudentAcademicEnrollmentController(
            StudentAcademicEnrollmentService enrollmentService
    ) {
        this.enrollmentService = enrollmentService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'PRINCIPAL')")
    public ResponseEntity<StudentAcademicEnrollmentResponse> createInitialEnrollment(
            @Valid @RequestBody StudentAcademicEnrollmentCreateRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(enrollmentService.createInitialEnrollment(request));
    }

    // Get one enrollment record using its enrollment ID.

    @GetMapping("/{enrollmentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PRINCIPAL', 'TEACHER')")
    public ResponseEntity<StudentAcademicEnrollmentResponse>
    getEnrollmentById(
            @PathVariable("enrollmentId") Long enrollmentId
    ) {
        return ResponseEntity.ok(
                enrollmentService.getEnrollmentById(enrollmentId)
        );
    }

    // Get a student's complete academic history.

    @GetMapping("/student/{studentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'PRINCIPAL', 'TEACHER')")
    public ResponseEntity<List<StudentAcademicEnrollmentResponse>>
    getStudentAcademicHistory(
            @PathVariable("studentId") Long studentId
    ) {
        return ResponseEntity.ok(
                enrollmentService.getStudentAcademicHistory(studentId)
        );
    }

    // Get a student's academic history for one academic year.

    @GetMapping(
            "/student/{studentId}/academic-year/{academicYearId}"
    )
    @PreAuthorize("hasAnyRole('ADMIN', 'PRINCIPAL', 'TEACHER')")
    public ResponseEntity<List<StudentAcademicEnrollmentResponse>>
    getStudentAcademicHistoryByYear(
            @PathVariable("studentId") Long studentId,
            @PathVariable("academicYearId") Long academicYearId
    ) {
        return ResponseEntity.ok(
                enrollmentService.getStudentAcademicHistoryByYear(
                        studentId,
                        academicYearId
                )
        );
    }

    // Get the student's unclosed enrollment.
    // Return 204 when the student exists but has no open enrollment.

    @GetMapping("/student/{studentId}/open")
    @PreAuthorize("hasAnyRole('ADMIN', 'PRINCIPAL', 'TEACHER')")
    public ResponseEntity<StudentAcademicEnrollmentResponse>
    findOpenEnrollmentByStudentId(
            @PathVariable("studentId") Long studentId
    ) {
        return enrollmentService
                .findOpenEnrollmentByStudentId(studentId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }
}