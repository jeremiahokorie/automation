package com.automation.core.commerce.model;


import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** A business category, such as Retail or Manufacturing, chosen when a business registers. */
@Builder
@Data
@AllArgsConstructor
@NoArgsConstructor
@Entity
public class BusinessType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    /** An inactive category is hidden from the form but kept on businesses that already use it. Null counts as active. */
    private Boolean active;

    public boolean isActive() {
        return active == null || active;
    }
}
