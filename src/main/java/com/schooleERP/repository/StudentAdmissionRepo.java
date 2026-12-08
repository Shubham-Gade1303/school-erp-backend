package com.schooleERP.repository;

import com.schooleERP.entity.StudentAdmission;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentAdmissionRepo extends JpaRepository<StudentAdmission, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from StudentAdmission a where a.id = :id")
    Optional<StudentAdmission> findByIdForUpdate(@Param("id") Long id);

    Optional<StudentAdmission> findByStudentId(Long studentId);

    List<StudentAdmission> findByAcademicYearId(Long academicYearId);

    List<StudentAdmission> findByStandardId(Long standardId);

    List<StudentAdmission> findByClassSectionId(Long classSectionId);

    List<StudentAdmission> findByAdmissionStatus(String admissionStatus);

    boolean existsByStudentId(Long studentId);
}

