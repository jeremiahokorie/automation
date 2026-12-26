package com.automation.core.transport.repository;

import com.automation.core.transport.model.TransportDocument;
import com.automation.core.transport.model.TransportDocumentInfo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TransportDocumentRepository extends JpaRepository<TransportDocument, Long> {

    Optional<TransportDocument> findByLicenceIdAndFieldName(Long licenceId, String fieldName);

    @Query("select new com.automation.core.transport.model.TransportDocumentInfo(d.fieldName, d.fileName, d.contentType, d.size)"
            + " from TransportDocument d where d.licenceId = :licenceId")
    List<TransportDocumentInfo> findInfo(@Param("licenceId") Long licenceId);
}
