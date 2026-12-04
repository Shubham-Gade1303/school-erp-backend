
package com.schooleERP.repository;

import com.schooleERP.entity.StudentStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StudentStatusHistoryRepo
        extends JpaRepository<StudentStatusHistory, Long> {

    List<StudentStatusHistory> findByStudentIdOrderByChangedAtDesc(Long studentId);
}
