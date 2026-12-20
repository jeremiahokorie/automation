package com.automation.core.settings.repository;

import com.automation.core.settings.model.SystemSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {

    List<SystemSetting> findBySettingKeyStartingWith(String prefix);
}
