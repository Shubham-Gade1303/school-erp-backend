package com.schooleERP.repository;

import com.schooleERP.entity.StudentAcademicEnrollment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface StudentAcademicEnrollmentRepo
        extends JpaRepository<StudentAcademicEnrollment, Long> {

    // A locking read also sees history committed after an enclosing MySQL transaction's snapshot.
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<StudentAcademicEnrollment> findFirstByStudent_IdOrderByEnrollmentDateAscIdAsc(Long studentId);

    // All enrollment records for a student, newest first.
    List<StudentAcademicEnrollment>
    findByStudent_IdOrderByEnrollmentDateDescIdDesc(
            Long studentId
    );

    // Enrollment records that have not been closed.
    // The service will enforce a maximum of one open enrollment.
    List<StudentAcademicEnrollment>
    findByStudent_IdAndEndDateIsNullOrderByEnrollmentDateDescIdDesc(
            Long studentId
    );

    // All of a student's enrollment records in one academic year.
    // Includes separate records created by section changes.
    List<StudentAcademicEnrollment>
    findByStudent_IdAndClassSection_AcademicYear_IdOrderByEnrollmentDateDescIdDesc(
            Long studentId,
            Long academicYearId
    );

    /*
     * Counts existing enrollment periods that overlap a proposed period.
     *
     * Date convention:
     * - startDate is included.
     * - endDate is excluded.
     * - A null endDate means the period has no recorded end.
     *
     * For a new enrollment:
     * - Pass null as excludedEnrollmentId.
     *
     * When validating a change to an existing enrollment:
     * - Pass that enrollment's ID as excludedEnrollmentId.
     *
     * Before calling this method, the service must validate:
     * - startDate is not null.
     * - endDate, when supplied, is after startDate.
     */
    @Query("""
            SELECT COUNT(e)
            FROM StudentAcademicEnrollment e
            WHERE e.student.id = :studentId
              AND (
                  :excludedEnrollmentId IS NULL
                  OR e.id <> :excludedEnrollmentId
              )
              AND (
                  e.endDate IS NULL
                  OR e.endDate > :startDate
              )
              AND (
                  :endDate IS NULL
                  OR e.enrollmentDate < :endDate
              )
            """)
    long countOverlappingEnrollments(
            @Param("studentId") Long studentId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate,
            @Param("excludedEnrollmentId") Long excludedEnrollmentId
    );
}
