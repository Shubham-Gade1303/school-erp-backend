package com.schooleERP.ServiceImpl;

import com.schooleERP.dto.StudentPromotionHistoryRequest;
import com.schooleERP.dto.StudentPromotionHistoryResponse;
import com.schooleERP.entity.AcademicYear;
import com.schooleERP.entity.ClassSection;
import com.schooleERP.entity.Standard;
import com.schooleERP.entity.Student;
import com.schooleERP.entity.StudentAcademicEnrollment;
import com.schooleERP.entity.StudentPromotionHistory;
import com.schooleERP.enums.EnrollmentStatus;
import com.schooleERP.enums.StudentStatus;
import com.schooleERP.repository.AcademicYearRepo;
import com.schooleERP.repository.ClassSectionRepo;
import com.schooleERP.repository.StandardRepo;
import com.schooleERP.repository.StudentAcademicEnrollmentRepo;
import com.schooleERP.repository.StudentPromotionHistoryRepo;
import com.schooleERP.repository.StudentRepo;
import com.schooleERP.service.StudentPromotionHistoryService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@Service
@Transactional
public class StudentPromotionHistoryServiceImpl
        implements StudentPromotionHistoryService {

    private final StudentPromotionHistoryRepo promotionHistoryRepo;
    private final StudentRepo studentRepo;
    private final AcademicYearRepo academicYearRepo;
    private final StandardRepo standardRepo;
    private final ClassSectionRepo classSectionRepo;
    private final StudentAcademicEnrollmentRepo enrollmentRepo;

    public StudentPromotionHistoryServiceImpl(
            StudentPromotionHistoryRepo promotionHistoryRepo,
            StudentRepo studentRepo,
            AcademicYearRepo academicYearRepo,
            StandardRepo standardRepo,
            ClassSectionRepo classSectionRepo,
            StudentAcademicEnrollmentRepo enrollmentRepo
    ) {
        this.promotionHistoryRepo = promotionHistoryRepo;
        this.studentRepo = studentRepo;
        this.academicYearRepo = academicYearRepo;
        this.standardRepo = standardRepo;
        this.classSectionRepo = classSectionRepo;
        this.enrollmentRepo = enrollmentRepo;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public StudentPromotionHistoryResponse createPromotion(
            StudentPromotionHistoryRequest request
    ) {
        if (!"PROMOTED".equalsIgnoreCase(request.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Status must be PROMOTED"
            );
        }

        // Lock the student before reading their current placement.
        Student student = studentRepo.findByIdForUpdate(request.getStudentId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Student not found"
                ));

        if (!student.isActive() || student.getStatus() != StudentStatus.ACTIVE) {
            throw conflict("Only an active student can be promoted");
        }

        ClassSection from = student.getClassSection();
        if (!from.getId().equals(request.getFromClassSectionId())) {
            throw conflict("Student is no longer in the selected source section");
        }

        ClassSection to = classSectionRepo
                .findByIdWithDetails(request.getToClassSectionId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Destination section not found"
                ));

        validatePlacement(from, request.getFromAcademicYearId(), request.getFromStandardId());
        validatePlacement(to, request.getToAcademicYearId(), request.getToStandardId());

        if (!to.isActive() || !to.getStandard().isActive()) {
            throw conflict("Choose an active destination standard and section");
        }

        if (!to.getAcademicYear().getStartDate().isAfter(from.getAcademicYear().getEndDate())
                || to.getStandard().getDisplayOrder() <= from.getStandard().getDisplayOrder()) {
            throw conflict("Choose a later academic year and a higher standard");
        }

        LocalDate effectiveDate = LocalDate.now();
        if (effectiveDate.isBefore(to.getAcademicYear().getStartDate())
                || effectiveDate.isAfter(to.getAcademicYear().getEndDate())) {
            throw conflict("Today's date must fall within the destination academic year");
        }

        List<StudentAcademicEnrollment> open = enrollmentRepo
                .findByStudent_IdAndEndDateIsNullOrderByEnrollmentDateDescIdDesc(
                        student.getId()
                );

        if (open.isEmpty()) {
            throw conflict("Create the student's initial academic enrollment before promotion");
        }
        if (open.size() > 1) {
            throw conflict("The student has multiple open enrollments. Correct the history first");
        }

        StudentAcademicEnrollment current = open.get(0);
        if (!current.getClassSection().getId().equals(from.getId())
                || current.getEnrollmentStatus() != EnrollmentStatus.ENROLLED) {
            throw conflict("The open enrollment must be ENROLLED in the source section");
        }

        if (!effectiveDate.isAfter(current.getEnrollmentDate())
                || enrollmentRepo.countOverlappingEnrollments(
                student.getId(), effectiveDate, null, current.getId()
        ) > 0) {
            throw conflict("The promotion date conflicts with existing enrollment history");
        }

        // endDate is exclusive. The new enrollment begins on the same date.
        current.setEndDate(effectiveDate);
        current.setEnrollmentStatus(EnrollmentStatus.PROMOTED);
        enrollmentRepo.saveAndFlush(current);

        StudentAcademicEnrollment next = new StudentAcademicEnrollment();
        next.setStudent(student);
        next.setClassSection(to);
        next.setEnrollmentDate(effectiveDate);
        next.setEnrollmentStatus(EnrollmentStatus.ENROLLED);
        enrollmentRepo.save(next);

        // The student was loaded in this transaction, so JPA persists this change.
        student.setClassSection(to);

        StudentPromotionHistory promotion = new StudentPromotionHistory();
        promotion.setStudent(student);
        promotion.setFromAcademicYear(from.getAcademicYear());
        promotion.setFromStandard(from.getStandard());
        promotion.setFromClassSection(from);
        promotion.setToAcademicYear(to.getAcademicYear());
        promotion.setToStandard(to.getStandard());
        promotion.setToClassSection(to);
        promotion.setPromotionDate(effectiveDate);
        promotion.setStatus("PROMOTED");
        promotion.setRemarks(request.getRemarks());

        return mapToResponse(promotionHistoryRepo.save(promotion));
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentPromotionHistoryResponse> getAllPromotions() {
        return promotionHistoryRepo.findAll()
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public StudentPromotionHistoryResponse getPromotionById(Long id) {
        return mapToResponse(requirePromotion(id));
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentPromotionHistoryResponse> getPromotionsByStudent(Long studentId) {
        if (!studentRepo.existsById(studentId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Student not found with id: " + studentId
            );
        }

        return promotionHistoryRepo.findByStudentId(studentId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentPromotionHistoryResponse> getPromotionsByFromAcademicYear(
            Long academicYearId
    ) {
        if (!academicYearRepo.existsById(academicYearId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Source academic year not found with id: " + academicYearId
            );
        }

        return promotionHistoryRepo.findByFromAcademicYearId(academicYearId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentPromotionHistoryResponse> getPromotionsByToAcademicYear(
            Long academicYearId
    ) {
        if (!academicYearRepo.existsById(academicYearId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Destination academic year not found with id: " + academicYearId
            );
        }

        return promotionHistoryRepo.findByToAcademicYearId(academicYearId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentPromotionHistoryResponse> getPromotionsByStatus(String status) {
        return promotionHistoryRepo.findByStatus(status)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    @Override
    public StudentPromotionHistoryResponse updatePromotion(
            Long id, StudentPromotionHistoryRequest request
    ) {
        StudentPromotionHistory promotion = requirePromotion(id);

        // Compare against the historical record. The student may have advanced again.
        if (!promotion.getStudent().getId().equals(request.getStudentId())
                || !promotion.getFromAcademicYear().getId().equals(request.getFromAcademicYearId())
                || !promotion.getFromStandard().getId().equals(request.getFromStandardId())
                || !promotion.getFromClassSection().getId().equals(request.getFromClassSectionId())
                || !promotion.getToAcademicYear().getId().equals(request.getToAcademicYearId())
                || !promotion.getToStandard().getId().equals(request.getToStandardId())
                || !promotion.getToClassSection().getId().equals(request.getToClassSectionId())
                || !promotion.getStatus().equalsIgnoreCase(request.getStatus())) {
            throw conflict("Only the remarks of a recorded promotion can be edited");
        }

        promotion.setRemarks(request.getRemarks());
        return mapToResponse(promotionHistoryRepo.save(promotion));
    }

    @Override
    public void deletePromotion(Long id) {
        StudentPromotionHistory promotion = requirePromotion(id);

        if ("PROMOTED".equalsIgnoreCase(promotion.getStatus())) {
            throw conflict("An applied promotion requires a reversal before it can be removed");
        }

        promotionHistoryRepo.delete(promotion);
    }

    private void validatePlacement(ClassSection section, Long yearId, Long standardId) {
        if (!section.getAcademicYear().getId().equals(yearId)
                || !section.getStandard().getId().equals(standardId)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The selected section does not belong to the supplied year and standard"
            );
        }
    }

    private StudentPromotionHistory requirePromotion(Long id) {
        return promotionHistoryRepo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Promotion not found with id: " + id
                ));
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private StudentPromotionHistoryResponse mapToResponse(StudentPromotionHistory promotion) {
        StudentPromotionHistoryResponse response = new StudentPromotionHistoryResponse();

        Student student = promotion.getStudent();
        AcademicYear fromYear = promotion.getFromAcademicYear();
        Standard fromStandard = promotion.getFromStandard();
        ClassSection fromSection = promotion.getFromClassSection();
        AcademicYear toYear = promotion.getToAcademicYear();
        Standard toStandard = promotion.getToStandard();
        ClassSection toSection = promotion.getToClassSection();

        response.setId(promotion.getId());
        response.setStudentId(student.getId());
        response.setStudentName(buildStudentName(student));

        response.setFromAcademicYearId(fromYear.getId());
        response.setFromAcademicYear(fromYear.getAcademicYear());
        response.setFromStandardId(fromStandard.getId());
        response.setFromStandard(fromStandard.getStandardName());
        response.setFromClassSectionId(fromSection.getId());
        response.setFromSection(fromSection.getSectionName());

        response.setToAcademicYearId(toYear.getId());
        response.setToAcademicYear(toYear.getAcademicYear());
        response.setToStandardId(toStandard.getId());
        response.setToStandard(toStandard.getStandardName());
        response.setToClassSectionId(toSection.getId());
        response.setToSection(toSection.getSectionName());

        response.setPromotionDate(promotion.getPromotionDate());
        response.setStatus(promotion.getStatus());
        response.setRemarks(promotion.getRemarks());
        return response;
    }

    private String buildStudentName(Student student) {
        StringBuilder name = new StringBuilder();

        if (student.getFirstName() != null && !student.getFirstName().isBlank()) {
            name.append(student.getFirstName());
        }
        if (student.getMiddleName() != null && !student.getMiddleName().isBlank()) {
            if (!name.isEmpty()) {
                name.append(" ");
            }
            name.append(student.getMiddleName());
        }
        if (student.getLastName() != null && !student.getLastName().isBlank()) {
            if (!name.isEmpty()) {
                name.append(" ");
            }
            name.append(student.getLastName());
        }
        return name.toString();
    }
}