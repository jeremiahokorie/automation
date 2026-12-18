package com.automation.core.commerce.repository;

import com.automation.core.commerce.model.BusinessType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BusinessTypeRepository extends JpaRepository<BusinessType, Long> {

    Optional<BusinessType> findFirstByNameIgnoreCase(String name);

    /** Nameless rows are ignored: they cannot be shown or chosen. */
    List<BusinessType> findByNameIsNotNullOrderByNameAsc();

    boolean existsByNameIsNotNull();
}
