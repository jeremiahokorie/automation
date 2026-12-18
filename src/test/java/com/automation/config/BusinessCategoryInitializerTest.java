package com.automation.config;

import com.automation.core.commerce.model.BusinessType;
import com.automation.core.commerce.repository.BusinessTypeRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BusinessCategoryInitializerTest {

    private final BusinessTypeRepository categories = mock(BusinessTypeRepository.class);
    private final BusinessCategoryInitializer initializer = new BusinessCategoryInitializer(categories);

    @Test
    void addsTheDefaultsWhenNoCategoryHasAName() {
        when(categories.existsByNameIsNotNull()).thenReturn(false);

        initializer.run(null);

        ArgumentCaptor<BusinessType> saved = ArgumentCaptor.forClass(BusinessType.class);
        verify(categories, times(BusinessCategoryInitializer.DEFAULTS.size())).save(saved.capture());
        assertTrue(saved.getAllValues().stream().allMatch(BusinessType::isActive));
        assertEquals("Agriculture", saved.getAllValues().get(0).getName());
    }

    @Test
    void leavesExistingCategoriesAlone() {
        when(categories.existsByNameIsNotNull()).thenReturn(true);

        initializer.run(null);

        verify(categories, never()).save(any());
    }
}
