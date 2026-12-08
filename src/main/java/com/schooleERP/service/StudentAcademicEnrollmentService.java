package com.schooleERP.service;

import com.schooleERP.dto.StudentAcademicEnrollmentCreateRequest;
import com.schooleERP.dto.StudentAcademicEnrollmentResponse;
import com.schooleERP.entity.StudentAdmission;

import java.util.List;
import java.util.Optional;

public interface StudentAcademicEnrollmentService {

    StudentAcademicEnrollmentResponse createInitialEnrollment(
            StudentAcademicEnrollmentCreateRequest request
    );

    void recordConfirmedAdmission(StudentAdmission admission);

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
