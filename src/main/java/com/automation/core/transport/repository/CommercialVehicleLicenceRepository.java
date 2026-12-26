package com.automation.core.transport.repository;

import com.automation.core.global.model.User;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.util.enums.Status;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CommercialVehicleLicenceRepository extends JpaRepository<CommercialVehicleLicence, Long> {

    Optional<CommercialVehicleLicence> findByPlateNumber(String plateNumber);

    Page<CommercialVehicleLicence> findByCreatedBy(User user, Pageable pageable);

    Page<CommercialVehicleLicence> findByStatus(Status status, Pageable pageable);

    Page<CommercialVehicleLicence> findByStatusAndCreatedBy(Status status, User user, Pageable pageable);

    long countByStatus(Status status);

    long countByCreatedBy(User user);

    long countByStatusAndCreatedBy(Status status, User user);
}
