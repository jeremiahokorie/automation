package com.automation.core.settings.repository;

import com.automation.core.settings.enums.BrandingAssetKind;
import com.automation.core.settings.model.BrandingAsset;
import com.automation.core.settings.model.BrandingAssetVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BrandingAssetRepository extends JpaRepository<BrandingAsset, BrandingAssetKind> {

    /** Versions only, so building the branding response does not load the images. */
    @Query("select new com.automation.core.settings.model.BrandingAssetVersion(a.kind, a.version, a.updatedAt) from BrandingAsset a")
    List<BrandingAssetVersion> findVersions();
}
