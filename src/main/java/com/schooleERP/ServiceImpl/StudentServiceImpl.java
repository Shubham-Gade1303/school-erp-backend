
package com.schooleERP.ServiceImpl;

import com.schooleERP.dto.StudentRequest;
import com.schooleERP.dto.StudentResponse;
import com.schooleERP.dto.StudentStatusRequest;

import com.schooleERP.entity.AdmissionSequence;
import com.schooleERP.entity.ClassSection;
import com.schooleERP.entity.Student;
import com.schooleERP.entity.StudentStatusHistory;

import com.schooleERP.enums.StudentStatus;

import com.schooleERP.repository.AdmissionSequenceRepo;
import com.schooleERP.repository.ClassSectionRepo;
import com.schooleERP.repository.StudentRepo;
import com.schooleERP.repository.StudentStatusHistoryRepo;

import com.schooleERP.service.StudentService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.AnonymousAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class StudentServiceImpl implements StudentService {

    private final StudentRepo studentRepo;

    private final ClassSectionRepo classSectionRepo;

    private final AdmissionSequenceRepo admissionSequenceRepo;

    private final StudentStatusHistoryRepo studentStatusHistoryRepo;


    // ================= CONSTRUCTOR =================

    public StudentServiceImpl(
            StudentRepo studentRepo,
            ClassSectionRepo classSectionRepo,
            AdmissionSequenceRepo admissionSequenceRepo,
            StudentStatusHistoryRepo studentStatusHistoryRepo
    ) {
        this.studentRepo = studentRepo;
        this.classSectionRepo = classSectionRepo;
        this.admissionSequenceRepo = admissionSequenceRepo;
        this.studentStatusHistoryRepo = studentStatusHistoryRepo;
    }


    // ================= CREATE STUDENT =================

    @Override
    public StudentResponse createStudent(StudentRequest request) {

        ClassSection classSection =
                getClassSection(request.getClassSectionId());

        Student student = new Student();

        mapRequestToEntity(
                student,
                request,
                classSection
        );

        // Automatic admission number
        student.setAdmissionNumber(generateAdmissionNumber());

        // Every newly admitted student is ACTIVE
        student.setStatus(StudentStatus.ACTIVE);
        student.setActive(true);

        Student savedStudent = studentRepo.save(student);

        return mapToResponse(savedStudent);
    }


    // ================= GET ALL STUDENTS =================

    @Override
    @Transactional(readOnly = true)
    public List<StudentResponse> getAllStudents() {

        return studentRepo.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }


    // ================= GET STUDENT BY ID =================

    @Override
    @Transactional(readOnly = true)
    public StudentResponse getStudentById(Long id) {

        Student student = getStudent(id);

        return mapToResponse(student);
    }


    // ================= GET BY ADMISSION NUMBER =================

    @Override
    @Transactional(readOnly = true)
    public StudentResponse getStudentByAdmissionNumber(
            String admissionNumber
    ) {

        Student student = studentRepo
                .findByAdmissionNumber(admissionNumber)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Student not found with admission number: "
                                + admissionNumber
                ));

        return mapToResponse(student);
    }


    // ================= GET BY CLASS SECTION =================

    @Override
    @Transactional(readOnly = true)
    public List<StudentResponse> getStudentsByClassSection(
            Long classSectionId
    ) {

        getClassSection(classSectionId);

        return studentRepo.findByClassSectionId(classSectionId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }


    // ================= GET ACTIVE STUDENTS =================

    @Override
    @Transactional(readOnly = true)
    public List<StudentResponse> getActiveStudents() {

        return studentRepo.findByStatus(StudentStatus.ACTIVE)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }


    // ================= UPDATE STUDENT =================

    @Override
    public StudentResponse updateStudent(
            Long id,
            StudentRequest request
    ) {

        Student student = getStudentForUpdate(id);

        ClassSection classSection =
                getClassSection(request.getClassSectionId());

        // Prevent class changes for non-active students
        if (student.getStatus() != StudentStatus.ACTIVE
                && !student.getClassSection().getId()
                .equals(classSection.getId())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Cannot change class of a non-active student"
            );
        }

        // Admission number and status remain unchanged
        mapRequestToEntity(
                student,
                request,
                classSection
        );

        Student updatedStudent = studentRepo.save(student);

        return mapToResponse(updatedStudent);
    }


    // ================= PREVENT PERMANENT DELETE =================

    @Override
    public void deleteStudent(Long id) {

        getStudent(id);

        throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Permanent student deletion is not allowed. "
                        + "Use student status management instead."
        );
    }


    // ================= UPDATE STUDENT STATUS =================

    @Override
    public StudentResponse updateStudentStatus(
            Long id,
            StudentStatusRequest request
    ) {

        if (request == null || request.getStatus() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Student status is required"
            );
        }

        if (request.getReason() == null
                || request.getReason().isBlank()
                || request.getReason().length() > 500) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid reason of up to 500 characters is required"
            );
        }

        String changedBy = getCurrentUsername();

        Student student = getStudentForUpdate(id);

        StudentStatus previousStatus = student.getStatus();

        StudentStatus newStatus = request.getStatus();

        // Validate status transition
        validateStatusTransition(
                previousStatus,
                newStatus
        );

        // Update current status
        student.setStatus(newStatus);

        // Synchronize old active field
        student.setActive(
                newStatus == StudentStatus.ACTIVE
        );

        Student updatedStudent = studentRepo.save(student);

        // Save status change history
        StudentStatusHistory history =
                new StudentStatusHistory();

        history.setStudent(updatedStudent);
        history.setPreviousStatus(previousStatus);
        history.setNewStatus(newStatus);
        history.setReason(request.getReason().trim());
        history.setChangedBy(changedBy);
        history.setChangedAt(Instant.now());

        studentStatusHistoryRepo.save(history);

        return mapToResponse(updatedStudent);
    }


    // ================= VALIDATE STATUS TRANSITION =================

    private void validateStatusTransition(
            StudentStatus currentStatus,
            StudentStatus newStatus
    ) {

        if (currentStatus == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Student status migration is required"
            );
        }

        if (currentStatus == newStatus) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Student already has status: " + newStatus
            );
        }

        // Graduation eligibility will be implemented separately
        if (newStatus == StudentStatus.GRADUATED) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Graduation eligibility must be verified first"
            );
        }

        boolean allowed = switch (currentStatus) {

            case ACTIVE ->
                    newStatus == StudentStatus.INACTIVE
                            || newStatus == StudentStatus.WITHDRAWN
                            || newStatus == StudentStatus.TRANSFERRED;

            case INACTIVE ->
                    newStatus == StudentStatus.ACTIVE
                            || newStatus == StudentStatus.WITHDRAWN
                            || newStatus == StudentStatus.TRANSFERRED;

            case WITHDRAWN, TRANSFERRED, GRADUATED -> false;
        };

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Invalid status transition from "
                            + currentStatus
                            + " to "
                            + newStatus
            );
        }
    }


    // ================= GET STUDENTS BY STATUS =================

    @Override
    @Transactional(readOnly = true)
    public List<StudentResponse> getStudentsByStatus(
            StudentStatus status
    ) {

        return studentRepo.findByStatus(status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }


    // ================= GET BY CLASS AND STATUS =================

    @Override
    @Transactional(readOnly = true)
    public List<StudentResponse> getStudentsByClassSectionAndStatus(
            Long classSectionId,
            StudentStatus status
    ) {

        getClassSection(classSectionId);

        return studentRepo
                .findByClassSectionIdAndStatus(
                        classSectionId,
                        status
                )
                .stream()
                .map(this::mapToResponse)
                .toList();
    }


    // ================= COUNT BY STATUS =================

    @Override
    @Transactional(readOnly = true)
    public long countStudentsByStatus(
            StudentStatus status
    ) {

        return studentRepo.countByStatus(status);
    }


    // ================= COUNT BY CLASS AND STATUS =================

    @Override
    @Transactional(readOnly = true)
    public long countStudentsByClassSectionAndStatus(
            Long classSectionId,
            StudentStatus status
    ) {

        getClassSection(classSectionId);

        return studentRepo.countByClassSectionIdAndStatus(
                classSectionId,
                status
        );
    }


    // ================= GET CURRENT USER =================

    private String getCurrentUsername() {

        Authentication authentication =
                SecurityContextHolder.getContext()
                        .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {

            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED,
                    "Authentication is required"
            );
        }

        return authentication.getName();
    }


    // ================= GENERATE ADMISSION NUMBER =================

    private String generateAdmissionNumber() {

        AdmissionSequence sequence =
                admissionSequenceRepo.saveAndFlush(
                        new AdmissionSequence()
                );

        return String.format(
                Locale.ROOT,
                "ADM%05d",
                sequence.getId()
        );
    }


    // ================= GET STUDENT =================

    private Student getStudent(Long id) {

        return studentRepo.findById(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Student not found with id: " + id
                ));
    }


    // ================= GET STUDENT FOR UPDATE =================

    private Student getStudentForUpdate(Long id) {

        return studentRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Student not found with id: " + id
                ));
    }


    // ================= GET CLASS SECTION =================

    private ClassSection getClassSection(Long classSectionId) {

        return classSectionRepo.findById(classSectionId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Class section not found with id: "
                                + classSectionId
                ));
    }


    // ================= REQUEST TO ENTITY =================

    private void mapRequestToEntity(
            Student student,
            StudentRequest request,
            ClassSection classSection
    ) {

        student.setFirstName(request.getFirstName());

        student.setMiddleName(request.getMiddleName());

        student.setLastName(request.getLastName());

        student.setDateOfBirth(request.getDateOfBirth());

        student.setGender(request.getGender());

        student.setBloodGroup(request.getBloodGroup());

        student.setClassSection(classSection);

        // Do not change admission number here
        // Do not change active field here
        // Do not change student status here
    }


    // ================= ENTITY TO RESPONSE =================

    private StudentResponse mapToResponse(Student student) {

        ClassSection classSection = student.getClassSection();

        StudentResponse response = new StudentResponse();

        response.setId(student.getId());

        response.setAdmissionNumber(student.getAdmissionNumber());

        response.setFirstName(student.getFirstName());

        response.setMiddleName(student.getMiddleName());

        response.setLastName(student.getLastName());

        response.setDateOfBirth(student.getDateOfBirth());

        response.setGender(student.getGender());

        response.setBloodGroup(student.getBloodGroup());

        response.setClassSectionId(classSection.getId());

        response.setSectionName(classSection.getSectionName());

        if (classSection.getStandard() != null) {

            response.setStandardName(
                    classSection.getStandard().getStandardName()
            );
        }

        if (classSection.getAcademicYear() != null) {

            response.setAcademicYear(
                    classSection.getAcademicYear().getAcademicYear()
            );
        }

        response.setActive(student.isActive());

        response.setStatus(student.getStatus());

        return response;
    }
}
