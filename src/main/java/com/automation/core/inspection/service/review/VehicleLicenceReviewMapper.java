package com.automation.core.inspection.service.review;

import com.automation.core.inspection.dto.response.ReviewApplicant;
import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.inspection.dto.response.ReviewSection;
import com.automation.core.inspection.model.Inspection;
import com.automation.core.tracking.enums.ServiceType;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.core.transport.repository.CommercialVehicleLicenceRepository;
import com.automation.core.transport.service.serviceImpl.TransportDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.automation.core.inspection.service.review.ReviewFields.*;

/** Commercial vehicle licences and their renewals. Documents are stored in the database. */
@Component
@RequiredArgsConstructor
public class VehicleLicenceReviewMapper implements ApplicationReviewMapper<CommercialVehicleLicence> {

    private final CommercialVehicleLicenceRepository repository;
    private final TransportDocumentService documents;

    @Override
    public Set<ServiceType> serviceTypes() {
        return Set.of(ServiceType.TRANSPORT_VEHICLE_LICENCE, ServiceType.TRANSPORT_VEHICLE_LICENCE_RENEWAL);
    }

    @Override public String label() { return ServiceType.TRANSPORT_VEHICLE_LICENCE.getLabel(); }
    @Override public Optional<CommercialVehicleLicence> linked(Inspection inspection) { return Optional.ofNullable(inspection.getCommercialVehicleLicence()); }
    @Override public Optional<CommercialVehicleLicence> find(Long id) { return repository.findById(id); }

    @Override
    public ReviewApplicant applicant(CommercialVehicleLicence v) {
        return new ReviewApplicant(text(v.getOwnerName()), text(v.getOwnerEmail()), text(v.getOwnerPhone()));
    }

    @Override
    public List<ReviewSection> sections(CommercialVehicleLicence v) {
        return List.of(
                section("Licence",
                        field("Licence number", v.getLicenceNumber()),
                        field("Expires on", v.getExpiresAt()),
                        field("Last renewed", v.getRenewedAt())),
                section("Owner",
                        field("Owner name", v.getOwnerName()),
                        field("Phone number", v.getOwnerPhone()),
                        field("Email", v.getOwnerEmail()),
                        field("Address", v.getOwnerAddress()),
                        localGovernment(v.getLocalGovernment()),
                        ward(v.getWard())),
                section("Vehicle",
                        field("Category", v.getVehicleCategory()),
                        field("Plate number", v.getPlateNumber()),
                        field("Chassis number", v.getChassisNumber()),
                        field("Engine number", v.getEngineNumber()),
                        field("Make", v.getMake()),
                        field("Model", v.getModel()),
                        field("Year of manufacture", v.getYearOfManufacture()),
                        field("Colour", v.getColour()),
                        field("Seating capacity", v.getSeatingCapacity())),
                section("Operation",
                        field("Route", v.getRoute()),
                        field("Motor park", v.getMotorPark()),
                        field("Union or association", v.getUnionName())));
    }

    @Override
    public List<ReviewDocument> documents(CommercialVehicleLicence v) {
        return documents.describe(v.getId());
    }

    @Override
    public DocumentFile open(CommercialVehicleLicence v, String documentId) {
        return documents.open(v.getId(), documentId);
    }
}
