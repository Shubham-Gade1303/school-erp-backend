package com.schooleERP.service;

import com.schooleERP.dto.StudentAcademicEnrollmentResponse;

import java.util.List;
import java.util.Optional;

public interface StudentAcademicEnrollmentService {

    StudentAcademicEnrollmentResponse getEnrollmentById(
            Long enrollmentId
    );

    List<StudentAcademicEnrollmentResponse> getStudentAcademicHistory(
            Long studentId
    );

    List<StudentAcademicEnrollmentResponse> getStudentAcademicHistoryByYear(
            Long studentId,
            Long academicYearId
    );

    Optional<StudentAcademicEnrollmentResponse> findOpenEnrollmentByStudentId(
            Long studentId
    );
}