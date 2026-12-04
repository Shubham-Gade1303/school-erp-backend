
package com.schooleERP.repository;

import com.schooleERP.entity.Student;
import com.schooleERP.enums.StudentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentRepo extends JpaRepository<Student, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM Student s WHERE s.id = :id")
    Optional<Student> findByIdForUpdate(@Param("id") Long id);

    // Existing methods

    Optional<Student> findByAdmissionNumber(String admissionNumber);

    boolean existsByAdmissionNumber(String admissionNumber);

    boolean existsByAdmissionNumberAndIdNot(String admissionNumber, Long id);

    List<Student> findByClassSectionId(Long classSectionId);

    List<Student> findByActiveTrue();


    // New student status management methods

    List<Student> findByStatus(StudentStatus status);

    List<Student> findByClassSectionIdAndStatus(Long classSectionId, StudentStatus status);

    long countByStatus(StudentStatus status);

    long countByClassSectionIdAndStatus(Long classSectionId, StudentStatus status);
}
