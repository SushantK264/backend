package com.unitech.masterdata.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.unitech.masterdata.entity.ComponentSequence;

import jakarta.persistence.LockModeType;

public interface ComponentSequenceRepository extends JpaRepository<ComponentSequence, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM ComponentSequence c WHERE c.componentNumber = :componentNumber")
    Optional<ComponentSequence> findForUpdate(@Param("componentNumber") String componentNumber);
}
