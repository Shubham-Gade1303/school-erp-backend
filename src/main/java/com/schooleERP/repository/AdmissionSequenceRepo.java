package com.schooleERP.repository;
import com.schooleERP.entity.AdmissionSequence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;


@Repository
public interface AdmissionSequenceRepo extends JpaRepository<AdmissionSequence, Long> {

}
