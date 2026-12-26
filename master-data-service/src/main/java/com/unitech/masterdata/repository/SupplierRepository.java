
package com.unitech.masterdata.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.Supplier;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    Optional<Supplier> findBySupplierCode(String supplierCode);

    boolean existsBySupplierCode(String supplierCode);
}
