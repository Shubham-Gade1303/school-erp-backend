package com.schooleERP.ServiceImpl;

import com.schooleERP.dto.StudentAcademicEnrollmentCreateRequest;
import com.schooleERP.dto.StudentAcademicEnrollmentResponse;
import com.schooleERP.entity.AcademicYear;
import com.schooleERP.entity.ClassSection;
import com.schooleERP.entity.Standard;
import com.schooleERP.entity.Student;
import com.schooleERP.entity.StudentAdmission;
import com.schooleERP.entity.StudentAcademicEnrollment;
import com.schooleERP.enums.EnrollmentStatus;
import com.schooleERP.enums.StudentStatus;
import com.schooleERP.repository.AcademicYearRepo;
import com.schooleERP.repository.ClassSectionRepo;
import com.schooleERP.repository.StudentAcademicEnrollmentRepo;
import com.schooleERP.repository.StudentRepo;
import com.schooleERP.service.StudentAcademicEnrollmentService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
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

    private final ClassSectionRepo classSectionRepo;

    public StudentAcademicEnrollmentServiceImpl(
            StudentAcademicEnrollmentRepo enrollmentRepo,
            StudentRepo studentRepo,
            AcademicYearRepo academicYearRepo,
            ClassSectionRepo classSectionRepo
    ) {
        this.enrollmentRepo = enrollmentRepo;
        this.studentRepo = studentRepo;
        this.academicYearRepo = academicYearRepo;
        this.classSectionRepo = classSectionRepo;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StudentAcademicEnrollmentResponse createInitialEnrollment(
            StudentAcademicEnrollmentCreateRequest request
    ) {
        validateInitialRequest(request);
        Long studentId = request.getStudentId();
        Long classSectionId = request.getClassSectionId();

        // The student row exists even when there is no enrollment row to lock yet.
        Student student = studentRepo.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Student not found with id: " + studentId));
        if (enrollmentRepo.findFirstByStudent_IdOrderByEnrollmentDateAscIdAsc(studentId).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Student already has academic enrollment history");
        }

        ClassSection section = classSectionRepo.findByIdWithDetails(classSectionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Class section not found with id: " + classSectionId));
        return mapToResponse(openEnrollment(student, section, request.getEnrollmentDate(), request.getRemarks()));
    }

    @Override
    @Transactional
    public void recordConfirmedAdmission(StudentAdmission admission) {
        // Admission writes already hold the student lock. Acquire it here too for other callers.
        Long studentId = admission.getStudent().getId();
        Student student = studentRepo.findByIdForUpdate(studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Student not found"));
        Optional<StudentAcademicEnrollment> first =
                enrollmentRepo.findFirstByStudent_IdOrderByEnrollmentDateAscIdAsc(studentId);
        if (first.isPresent()) {
            StudentAcademicEnrollment existing = first.get();
            if (existing.getClassSection().getId().equals(admission.getClassSection().getId())
                    && existing.getEnrollmentDate().equals(admission.getAdmissionDate())) {
                return;
            }
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Admission details differ from the student's first enrollment");
        }
        openEnrollment(student, admission.getClassSection(), admission.getAdmissionDate(), admission.getRemarks());
    }

    private StudentAcademicEnrollment openEnrollment(
            Student student, ClassSection section, LocalDate start, String remarks
    ) {
        if (student.getStatus() != StudentStatus.ACTIVE || !student.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Only an active student can start an enrollment");
        }
        if (!section.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Class section is inactive");
        }
        if (!section.getId().equals(student.getClassSection().getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Class section must match the student's current assignment");
        }
        AcademicYear year = section.getAcademicYear();
        if (start.isBefore(year.getStartDate()) || start.isAfter(year.getEndDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Enrollment date must fall within the section's academic year");
        }

        StudentAcademicEnrollment enrollment = new StudentAcademicEnrollment();
        enrollment.setStudent(student);
        enrollment.setClassSection(section);
        enrollment.setEnrollmentDate(start);
        enrollment.setEnrollmentStatus(EnrollmentStatus.ENROLLED);
        enrollment.setRemarks(remarks);
        return enrollmentRepo.save(enrollment);
    }

    private void validateInitialRequest(StudentAcademicEnrollmentCreateRequest request) {
        if (request == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enrollment request is required");
        }
        validatePositiveId(request.getStudentId(), "Student ID");
        validatePositiveId(request.getClassSectionId(), "Class section ID");
        if (request.getEnrollmentDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enrollment date is required");
        }
        if (request.getRemarks() != null && request.getRemarks().length() > 500) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Remarks must not exceed 500 characters");
        }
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
