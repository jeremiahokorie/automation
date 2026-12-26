package com.automation.core.settings.repository;

import com.automation.core.settings.enums.SignatoryKey;
import com.automation.core.settings.model.PermitSignatureImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PermitSignatureImageRepository extends JpaRepository<PermitSignatureImage, SignatoryKey> {
}
