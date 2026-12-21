package com.automation.core.lands.repository;

import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.LandDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LandDocumentRepository extends JpaRepository<LandDocument, Long> {

    Optional<LandDocument> findByOwnerTypeAndApplicationIdAndFieldName(LandDocumentOwner ownerType, Long applicationId, String fieldName);
}
