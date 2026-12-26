package com.automation.core.lands.repository;

import com.automation.core.lands.model.LandDocumentInfo;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;
import com.automation.core.lands.enums.LandDocumentOwner;
import com.automation.core.lands.model.LandDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LandDocumentRepository extends JpaRepository<LandDocument, Long> {

    Optional<LandDocument> findByOwnerTypeAndApplicationIdAndFieldName(LandDocumentOwner ownerType, Long applicationId, String fieldName);

    /** The application's documents without loading their content. */
    @Query("select new com.automation.core.lands.model.LandDocumentInfo(d.fieldName, d.fileName, d.contentType, d.size)"
            + " from LandDocument d where d.ownerType = :ownerType and d.applicationId = :applicationId")
    List<LandDocumentInfo> findInfo(@Param("ownerType") LandDocumentOwner ownerType, @Param("applicationId") Long applicationId);
}
