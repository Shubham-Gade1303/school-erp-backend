
package com.schooleERP.service;

import com.schooleERP.dto.StudentRequest;
import com.schooleERP.dto.StudentResponse;
import com.schooleERP.dto.StudentStatusRequest;
import com.schooleERP.enums.StudentStatus;

import java.util.List;

public interface StudentService {

    // Existing student management methods

    StudentResponse createStudent(StudentRequest request);

    List<StudentResponse> getAllStudents();

    StudentResponse getStudentById(Long id);

    StudentResponse getStudentByAdmissionNumber(
            String admissionNumber
    );

    List<StudentResponse> getStudentsByClassSection(
            Long classSectionId
    );

    List<StudentResponse> getActiveStudents();

    StudentResponse updateStudent(
            Long id,
            StudentRequest request
    );

    void deleteStudent(Long id);


    // New student status management methods

    StudentResponse updateStudentStatus(Long id, StudentStatusRequest request);

    List<StudentResponse> getStudentsByStatus(StudentStatus status);

    List<StudentResponse> getStudentsByClassSectionAndStatus(Long classSectionId, StudentStatus status);

    long countStudentsByStatus(StudentStatus status);

    long countStudentsByClassSectionAndStatus(Long classSectionId, StudentStatus status);
}
