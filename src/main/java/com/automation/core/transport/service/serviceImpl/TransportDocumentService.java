package com.automation.core.transport.service.serviceImpl;

import com.automation.core.global.exception.ApiException;
import com.automation.core.inspection.dto.response.ReviewDocument;
import com.automation.core.inspection.service.review.DocumentFile;
import com.automation.core.lands.service.serviceImpl.LandDocumentService;
import com.automation.core.transport.model.CommercialVehicleLicence;
import com.automation.core.transport.model.TransportDocument;
import com.automation.core.transport.model.TransportDocumentInfo;
import com.automation.core.transport.repository.TransportDocumentRepository;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The documents of a commercial vehicle licence, stored in the database. Each file is checked (PDF, JPG or PNG,
 * 1 MB or smaller) before anything is saved, with the same rules as customary land documents.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransportDocumentService {

    /**
     * A document field: its id in the API, its label, and whether a first application and a renewal must send it.
     * Insurance and roadworthiness run out every year, so a renewal sends new ones.
     */
    public record Field(String id, String label, boolean requiredToApply, boolean requiredToRenew) {
    }

    public static final List<Field> FIELDS = List.of(
            new Field("vehicleRegistration", "Vehicle registration papers", true, false),
            new Field("proofOfOwnership", "Proof of ownership", true, false),
            new Field("insuranceCertificate", "Insurance certificate", true, true),
            new Field("roadworthinessCertificate", "Roadworthiness certificate", true, true),
            new Field("ownerIdentification", "Owner's means of identification", true, false),
            new Field("passportPhoto", "Owner's passport photograph", true, false),
            new Field("unionMembership", "Union or association membership", false, false));

    private static final Map<String, Field> BY_ID = FIELDS.stream().collect(Collectors.toMap(Field::id, Function.identity()));

    private final TransportDocumentRepository repository;

    /** A document checked but not yet saved. */
    public record Checked(Field field, MultipartFile file, LandDocumentService.Checked content) {
    }

    /**
     * Checks every file part. "data" is the form (a browser may send it as a file named "blob"); empty parts are
     * skipped; an unknown part, a part sent twice or a missing required document is refused.
     */
    public List<Checked> check(Map<String, MultipartFile> files, boolean renewal) {
        List<Checked> checked = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (files != null) {
            for (Map.Entry<String, MultipartFile> entry : files.entrySet()) {
                String name = entry.getKey();
                MultipartFile file = entry.getValue();
                if ("data".equals(name) || file == null || file.isEmpty()) {
                    continue;
                }
                Field field = BY_ID.get(name);
                if (field == null) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "'" + name + "' is not a vehicle licence document. Send "
                            + String.join(", ", FIELDS.stream().map(Field::id).toList()) + ".");
                }
                if (!seen.add(field.id())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, field.label() + " was sent twice.");
                }
                checked.add(new Checked(field, file, LandDocumentService.checkFile(field.label(), file)));
            }
        }
        List<String> missing = FIELDS.stream()
                .filter(f -> renewal ? f.requiredToRenew() : f.requiredToApply())
                .filter(f -> !seen.contains(f.id()))
                .map(Field::label)
                .toList();
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Upload the " + String.join(", ", missing).toLowerCase(Locale.ROOT) + ".");
        }
        return checked;
    }

    /** Saves (or replaces) the checked documents. Call inside the licence's transaction, after it has an id. */
    public void store(CommercialVehicleLicence licence, List<Checked> documents) {
        for (Checked document : documents) {
            TransportDocument row = repository.findByLicenceIdAndFieldName(licence.getId(), document.field().id())
                    .orElseGet(TransportDocument::new);
            row.setLicenceId(licence.getId());
            row.setFieldName(document.field().id());
            row.setFileName(LandDocumentService.fileName(document.file()));
            row.setContentType(document.content().contentType());
            row.setSize(document.content().bytes().length);
            row.setContent(document.content().bytes());
            row.setUploadedAt(LocalDateTime.now());
            row.setUploadedBy(SecurityUtils.getCurrentUserEmail());
            repository.save(row);
        }
        log.info("Vehicle licence {}: {} uploaded by {}", licence.getId(),
                documents.stream().map(d -> d.field().id()).toList(), SecurityUtils.getCurrentUserEmail());
    }

    /** Every document field of the licence, in order, with what was stored; never the content. */
    public List<ReviewDocument> describe(Long licenceId) {
        Map<String, TransportDocumentInfo> stored = repository.findInfo(licenceId).stream()
                .collect(Collectors.toMap(TransportDocumentInfo::fieldName, Function.identity(), (a, b) -> a));
        return FIELDS.stream().map(field -> {
            TransportDocumentInfo info = stored.get(field.id());
            return info == null ? ReviewDocument.unavailable(field.id(), field.label())
                    : new ReviewDocument(field.id(), field.label(), info.fileName(), info.contentType(), info.size(), true);
        }).toList();
    }

    /** A stored document; 404 "This document was not uploaded" for an unknown field or one never sent. */
    public DocumentFile open(Long licenceId, String documentId) {
        if (!BY_ID.containsKey(documentId)) {
            throw notUploaded();
        }
        TransportDocument row = repository.findByLicenceIdAndFieldName(licenceId, documentId).orElseThrow(TransportDocumentService::notUploaded);
        return new DocumentFile(row.getFileName(), row.getContentType(), row.getContent());
    }

    private static ApiException notUploaded() {
        return new ApiException(HttpStatus.NOT_FOUND, "This document was not uploaded");
    }
}
