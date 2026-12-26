
package com.unitech.masterdata.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.Component;

public interface ComponentRepository extends JpaRepository<Component, Long> {

    Optional<Component> findByComponentNumber(String componentNumber);

    boolean existsByComponentNumber(String componentNumber);
}
