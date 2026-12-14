package com.automation.core.payment.service;

import com.automation.core.payment.dto.response.FeeResponse;
import com.automation.core.revenue.model.RevenueHead;
import com.automation.core.revenue.repository.RevenueHeadRepository;
import com.automation.core.tracking.enums.ServiceType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Application fees are revenue heads whose revenueHeadCode is the ServiceType name. */
@Service
@RequiredArgsConstructor
public class FeeService {

    public static final String CURRENCY = "NGN";

    private final RevenueHeadRepository revenueHeadRepository;

    public Optional<BigDecimal> findFee(ServiceType type) {
        return revenueHeadRepository.findByRevenueHeadCode(type.name()).map(RevenueHead::getAmount);
    }

    public List<FeeResponse> getFees() {
        return Arrays.stream(ServiceType.values())
                .map(type -> new FeeResponse(type, type.getLabel(), findFee(type).orElse(null), CURRENCY))
                .toList();
    }
}
