package com.unitech.masterdata.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.PrinterConfiguration;

public interface PrinterConfigurationRepository extends JpaRepository<PrinterConfiguration, Long> {

    Optional<PrinterConfiguration> findByConfigName(String configName);
}
