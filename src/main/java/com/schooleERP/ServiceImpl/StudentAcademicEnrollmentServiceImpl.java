package com.schooleERP.ServiceImpl;

import com.schooleERP.dto.StudentAcademicEnrollmentResponse;
import com.schooleERP.entity.AcademicYear;
import com.schooleERP.entity.ClassSection;
import com.schooleERP.entity.Standard;
import com.schooleERP.entity.Student;
import com.schooleERP.entity.StudentAcademicEnrollment;
import com.schooleERP.repository.AcademicYearRepo;
import com.schooleERP.repository.StudentAcademicEnrollmentRepo;
import com.schooleERP.repository.StudentRepo;
import com.schooleERP.service.StudentAcademicEnrollmentService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@Transactional(readOnly = true)
public class StudentAcademicEnrollmentServiceImpl
        implements StudentAcademicEnrollmentService {

    private final StudentAcademicEnrollmentRepo enrollmentRepo;

    private final StudentRepo studentRepo;

    private final AcademicYearRepo academicYearRepo;

    public StudentAcademicEnrollmentServiceImpl(
            StudentAcademicEnrollmentRepo enrollmentRepo,
            StudentRepo studentRepo,
            AcademicYearRepo academicYearRepo
    ) {
        this.enrollmentRepo = enrollmentRepo;
        this.studentRepo = studentRepo;
        this.academicYearRepo = academicYearRepo;
    }

    // Get one enrollment record.

    @Override
    public StudentAcademicEnrollmentResponse getEnrollmentById(
            Long enrollmentId
    ) {
        validatePositiveId(enrollmentId, "Enrollment ID");

        StudentAcademicEnrollment enrollment = enrollmentRepo
                .findById(enrollmentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Academic enrollment not found with id: "
                                + enrollmentId
                ));

        return mapToResponse(enrollment);
    }

    // Get a student's complete academic history, newest first.

    @Override
    public List<StudentAcademicEnrollmentResponse>
    getStudentAcademicHistory(Long studentId) {

        requireStudentExists(studentId);

        return enrollmentRepo
                .findByStudent_IdOrderByEnrollmentDateDescIdDesc(
                        studentId
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Get a student's academic history for one academic year.

    @Override
    public List<StudentAcademicEnrollmentResponse>
    getStudentAcademicHistoryByYear(
            Long studentId,
            Long academicYearId
    ) {
        requireStudentExists(studentId);
        requireAcademicYearExists(academicYearId);

        return enrollmentRepo
                .findByStudent_IdAndClassSection_AcademicYear_IdOrderByEnrollmentDateDescIdDesc(
                        studentId,
                        academicYearId
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    // Find the student's unclosed enrollment.
    // "Open" means endDate is null.

    @Override
    public Optional<StudentAcademicEnrollmentResponse>
    findOpenEnrollmentByStudentId(Long studentId) {

        requireStudentExists(studentId);

        List<StudentAcademicEnrollment> openEnrollments =
                enrollmentRepo
                        .findByStudent_IdAndEndDateIsNullOrderByEnrollmentDateDescIdDesc(
                                studentId
                        );

        if (openEnrollments.size() > 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Multiple open academic enrollments found for student: "
                            + studentId
                            + ". The enrollment history needs correction."
            );
        }

        if (openEnrollments.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(
                mapToResponse(openEnrollments.get(0))
        );
    }

    // Validate that an ID is present and positive.

    private void validatePositiveId(
            Long id,
            String fieldName
    ) {
        if (id == null || id <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    fieldName + " must be a positive number"
            );
        }
    }

    // Distinguish an unknown student from a student with no history.

    private void requireStudentExists(Long studentId) {
        validatePositiveId(studentId, "Student ID");

        if (!studentRepo.existsById(studentId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Student not found with id: " + studentId
            );
        }
    }

    // Validate the academic year used by the history filter.

    private void requireAcademicYearExists(Long academicYearId) {
        validatePositiveId(academicYearId, "Academic year ID");

        if (!academicYearRepo.existsById(academicYearId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Academic year not found with id: "
                            + academicYearId
            );
        }
    }

    // Convert an enrollment entity into the API response DTO.

    private StudentAcademicEnrollmentResponse mapToResponse(
            StudentAcademicEnrollment enrollment
    ) {
        Student student = enrollment.getStudent();

        // Use this enrollment's class section.
        // The student's current class may have changed since then.
        ClassSection classSection = enrollment.getClassSection();

        AcademicYear academicYear = classSection.getAcademicYear();

        Standard standard = classSection.getStandard();

        StudentAcademicEnrollmentResponse response =
                new StudentAcademicEnrollmentResponse();

        response.setId(enrollment.getId());

        response.setStudentId(student.getId());
        response.setAdmissionNumber(student.getAdmissionNumber());
        response.setStudentName(buildStudentName(student));

        response.setAcademicYearId(academicYear.getId());
        response.setAcademicYear(academicYear.getAcademicYear());

        response.setStandardId(standard.getId());
        response.setStandardName(standard.getStandardName());

        response.setClassSectionId(classSection.getId());
        response.setSectionName(classSection.getSectionName());

        response.setEnrollmentDate(enrollment.getEnrollmentDate());
        response.setEndDate(enrollment.getEndDate());

        response.setEnrollmentStatus(enrollment.getEnrollmentStatus());
        response.setRemarks(enrollment.getRemarks());

        response.setCreatedAt(enrollment.getCreatedAt());
        response.setUpdatedAt(enrollment.getUpdatedAt());

        response.setVersion(enrollment.getVersion());

        return response;
    }

    // Build a name while handling an optional middle name.

    private String buildStudentName(Student student) {
        return Stream.of(
                        student.getFirstName(),
                        student.getMiddleName(),
                        student.getLastName()
                )
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .collect(Collectors.joining(" "));
    }
}