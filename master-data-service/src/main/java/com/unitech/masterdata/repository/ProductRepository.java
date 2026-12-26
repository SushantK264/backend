
package com.unitech.masterdata.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.unitech.masterdata.entity.Product;

public interface ProductRepository extends JpaRepository<Product, Long> {

    Optional<Product> findByProductNumber(String productNumber);

    boolean existsByProductNumber(String productNumber);
}
