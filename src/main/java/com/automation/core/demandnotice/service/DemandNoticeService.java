package com.automation.core.demandnotice.service;

import com.automation.config.DemandNoticeProperties;
import com.automation.core.commerce.model.BusinessRegistration;
import com.automation.core.commerce.repository.BusinessRepository;
import com.automation.core.demandnotice.dto.request.DemandNoticeLineRequest;
import com.automation.core.demandnotice.dto.request.DemandNoticeRequest;
import com.automation.core.demandnotice.dto.request.RevisionRequest;
import com.automation.core.demandnotice.dto.request.ServiceRequest;
import com.automation.core.demandnotice.dto.response.*;
import com.automation.core.demandnotice.enums.*;
import com.automation.core.demandnotice.model.*;
import com.automation.core.demandnotice.repository.*;
import com.automation.core.global.exception.ApiException;
import com.automation.core.global.model.User;
import com.automation.core.global.repository.UserRepository;
import com.automation.core.mda.model.mdaModel;
import com.automation.core.mda.repository.mdaRepository;
import com.automation.core.revenue.model.RevenueHead;
import com.automation.core.revenue.repository.RevenueHeadRepository;
import com.automation.core.settings.service.BrandingService;
import com.automation.util.PermitUtil;
import com.automation.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.math.BigDecimal;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Demand notices from draft to close. Staff (DN_W) prepare, submit, issue, serve and revise; a super admin or global
 * admin approves or rejects, and never one they prepared or submitted. An issued notice is never edited: a
 * correction is a revision that goes through the same approval and replaces it once issued.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemandNoticeService {

    private final DemandNoticeRepository noticeRepository;
    private final DemandNoticeEventRepository eventRepository;
    private final DemandNoticeAdjustmentRepository adjustmentRepository;
    private final DemandNoticeObjectionRepository objectionRepository;
    private final DemandNoticePaymentRepository paymentRepository;
    private final DemandNoticeDocumentRepository documentRepository;
    private final DemandNoticeNumbering numbering;
    private final DemandNoticeRules rules;
    private final DemandNoticeSupport support;
    private final DemandNoticeNotifier notifier;
    private final DemandNoticeProperties properties;
    private final UserRepository userRepository;
    private final BusinessRepository businessRepository;
    private final mdaRepository mdaRepository;
    private final RevenueHeadRepository revenueHeadRepository;
    private final BrandingService brandingService;

    @Value("${portal.url:}")
    private String portalUrl;

    // --- reading ---

    @Transactional(readOnly = true)
    public Page<DemandNoticeSummary> list(DemandNoticeStatus status, DemandNoticeType type, Long payerId, Long mdaId,
                                          boolean overdue, String search, Pageable pageable) {
        String pattern = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
        return noticeRepository.search(status, type, payerId, mdaId, overdue, DemandNoticeSupport.LIVE, LocalDate.now(),
                pattern, pageable).map(DemandNoticeMapper::summary);
    }

    @Transactional(readOnly = true)
    public DemandNoticeResponse get(Long id) {
        return staffView(support.find(id));
    }

    @Transactional(readOnly = true)
    public List<DemandNoticeEventResponse> history(Long id) {
        support.find(id);
        return eventRepository.findByNoticeIdOrderByPerformedAtDescIdDesc(id).stream().map(DemandNoticeMapper::event).toList();
    }

    @Transactional(readOnly = true)
    public DemandNoticeDashboard dashboard() {
        Map<String, Long> counts = new LinkedHashMap<>();
        Arrays.stream(DemandNoticeStatus.values()).forEach(s -> counts.put(s.name(), 0L));
        noticeRepository.countByStatus().forEach(row -> counts.put(((DemandNoticeStatus) row[0]).name(), (Long) row[1]));
        List<MdaTotals> byMda = noticeRepository.totalsByMda(DemandNoticeSupport.COUNTED).stream().map(row -> {
            BigDecimal billed = (BigDecimal) row[3];
            BigDecimal reduced = (BigDecimal) row[4];
            BigDecimal paid = (BigDecimal) row[5];
            return new MdaTotals((Long) row[0], (String) row[1], (Long) row[2], billed, reduced, paid,
                    billed.subtract(reduced).subtract(paid));
        }).toList();
        return new DemandNoticeDashboard(counts, noticeRepository.countOverdue(DemandNoticeSupport.LIVE, LocalDate.now()),
                counts.get(DemandNoticeStatus.PENDING_APPROVAL.name()),
                adjustmentRepository.findByStatusOrderByRequestedAtAsc(DecisionStatus.PENDING, PageRequest.of(0, 1)).getTotalElements(),
                objectionRepository.findByStatusOrderByRecordedAtAsc(ObjectionStatus.PENDING, PageRequest.of(0, 1)).getTotalElements(),
                byMda);
    }

    /** For choosing the payer of a new notice. At least 3 characters; at most 20 results. */
    @Transactional(readOnly = true)
    public List<PayerOption> findPayers(String search) {
        String text = search == null ? "" : search.trim();
        if (text.length() < 3) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter at least 3 characters to search");
        }
        return userRepository.searchPayers("%" + text.toLowerCase(Locale.ROOT) + "%", text, PageRequest.of(0, 20)).stream()
                .map(u -> new PayerOption(u.getId(), DemandNoticeSupport.displayName(u), u.getEmail(), u.getPhoneNumber(),
                        u.getAbsin(), profileAddress(u)))
                .toList();
    }

    /** Revenue items that can be billed for an MDA (or all, without mdaId), for the liability picker. */
    @Transactional(readOnly = true)
    public List<RevenueItemOption> revenueItems(Long mdaId) {
        return revenueHeadRepository.findAll().stream()
                .map(h -> new RevenueItemOption(h.getId(), h.getName(), h.getRevenueHeadCode(),
                        h.getMdas() == null ? List.of() : h.getMdas().stream().map(mdaModel::getId).toList()))
                .filter(o -> mdaId == null || o.mdaIds().isEmpty() || o.mdaIds().contains(mdaId))
                .sorted(Comparator.comparing(RevenueItemOption::name, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    /** The PDF as issued. Cancelled and replaced notices are stamped so a copy cannot pass for a live one. */
    @Transactional(readOnly = true)
    public NoticeDocument document(Long id) {
        return document(support.find(id));
    }

    // --- the payer's own notices ---

    @Transactional(readOnly = true)
    public Page<DemandNoticeSummary> mine(Pageable pageable) {
        return noticeRepository.findIssuedToPayer(support.requireCurrentUser().getId(), pageable).map(DemandNoticeMapper::summary);
    }

    @Transactional(readOnly = true)
    public DemandNoticeResponse mine(String noticeNumber) {
        DemandNotice notice = ownNotice(noticeNumber);
        return DemandNoticeMapper.detail(notice, false, null, adjustmentRepository.findByNoticeIdOrderByIdDesc(notice.getId())
                        .stream().filter(a -> a.getStatus() == DecisionStatus.APPROVED).toList(),
                objectionRepository.findByNoticeIdOrderByIdDesc(notice.getId()),
                paymentRepository.findByNoticeIdOrderByReceivedAtAscIdAsc(notice.getId()), rules.payerActions(notice));
    }

    @Transactional(readOnly = true)
    public NoticeDocument myDocument(String noticeNumber) {
        return document(ownNotice(noticeNumber));
    }

    // --- preparing ---

    @Transactional
    public DemandNoticeResponse create(DemandNoticeRequest request) {
        User by = support.requireCurrentUser();
        User payer = userRepository.findById(request.payerId())
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Payer not found"));
        DemandNotice notice = DemandNotice.builder().type(request.type()).status(DemandNoticeStatus.DRAFT).payer(payer)
                .createdById(by.getId()).createdByName(DemandNoticeSupport.displayName(by)).createdAt(LocalDateTime.now())
                .build();
        fill(notice, request.businessId(), request.payerAddress(), request.notes(), request.lines());
        noticeRepository.save(notice);
        support.record(notice, DemandNoticeAction.CREATED, null, null, by);
        return staffView(notice);
    }

    /** Replaces a draft or rejected notice, its liabilities included. A revision keeps its payer. */
    @Transactional
    public DemandNoticeResponse update(Long id, DemandNoticeRequest request) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(id);
        if (!notice.getStatus().isEditable()) {
            throw new ApiException(HttpStatus.CONFLICT, "Only a draft or rejected notice can be changed. Revise an issued notice instead");
        }
        if (!notice.getPayer().getId().equals(request.payerId())) {
            if (notice.getRevisionOf() != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "A revision must stay addressed to the same payer");
            }
            notice.setPayer(userRepository.findById(request.payerId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Payer not found")));
        }
        notice.setType(request.type());
        fill(notice, request.businessId(), request.payerAddress(), request.notes(), request.lines());
        support.record(notice, DemandNoticeAction.UPDATED, notice.getStatus(), null, by);
        return staffView(notice);
    }

    @Transactional
    public DemandNoticeResponse submit(Long id) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(id);
        if (!notice.getStatus().isEditable()) {
            throw new ApiException(HttpStatus.CONFLICT, "Only a draft or rejected notice can be submitted for approval");
        }
        checkRevisionTotal(notice);
        checkNotBilledElsewhere(notice);
        DemandNoticeStatus from = notice.getStatus();
        notice.setStatus(DemandNoticeStatus.PENDING_APPROVAL);
        notice.setSubmittedById(by.getId());
        notice.setSubmittedAt(LocalDateTime.now());
        support.record(notice, DemandNoticeAction.SUBMITTED, from, null, by);
        return staffView(notice);
    }

    // --- deciding (super admin or global admin) ---

    @Transactional
    public DemandNoticeResponse approve(Long id, String note) {
        SecurityUtils.requireSuperAdmin(DemandNoticeSupport.DECISION_DENIED);
        User by = support.requireCurrentUser();
        DemandNotice notice = pendingApproval(id);
        DemandNoticeSupport.requireDifferentPerson(by, notice.getCreatedById(), notice.getSubmittedById());
        checkRevisionTotal(notice);
        checkNotBilledElsewhere(notice);
        decide(notice, DemandNoticeStatus.APPROVED, DemandNoticeSupport.optional(note), by);
        support.record(notice, DemandNoticeAction.APPROVED, DemandNoticeStatus.PENDING_APPROVAL, notice.getDecisionNote(), by);
        return staffView(notice);
    }

    @Transactional
    public DemandNoticeResponse reject(Long id, String note) {
        SecurityUtils.requireSuperAdmin(DemandNoticeSupport.DECISION_DENIED);
        User by = support.requireCurrentUser();
        DemandNotice notice = pendingApproval(id);
        DemandNoticeSupport.requireDifferentPerson(by, notice.getCreatedById(), notice.getSubmittedById());
        String reason = DemandNoticeSupport.reason(note, 10, 500, "The reason for rejecting");
        decide(notice, DemandNoticeStatus.REJECTED, reason, by);
        support.record(notice, DemandNoticeAction.REJECTED, DemandNoticeStatus.PENDING_APPROVAL, reason, by);
        return staffView(notice);
    }

    // --- issuing and serving ---

    /**
     * Numbers the approved notice, fixes its document and makes it visible to the payer. A revision takes over what
     * was paid on the notice it replaces, which is closed as SUPERSEDED.
     */
    @Transactional
    public DemandNoticeResponse issue(Long id) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(id);
        if (notice.getStatus() != DemandNoticeStatus.APPROVED) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an approved notice can be issued");
        }
        LocalDateTime now = LocalDateTime.now();
        DemandNotice replaced = notice.getRevisionOf() == null ? null : support.lock(notice.getRevisionOf().getId());
        if (replaced != null) {
            rules.requireReplaceable(replaced);
            notice.setNoticeNumber(DemandNotice.rootNumber(replaced.getNoticeNumber()) + "-R" + notice.getRevisionNumber());
        } else {
            notice.setNoticeNumber(numbering.next(notice.getType(), Year.now()));
        }
        notice.setStatus(DemandNoticeStatus.ISSUED);
        notice.setIssuedAt(now);
        notice.setIssuedByName(DemandNoticeSupport.displayName(by));

        if (replaced != null) {
            BigDecimal carried = replaced.paid();
            if (carried.signum() > 0) {
                BigDecimal excess = DemandNoticeSupport.allocatePayment(notice, carried);
                noticeRepository.save(notice);
                paymentRepository.save(DemandNoticePayment.builder().notice(notice).source(PaymentSource.CARRIED_FORWARD)
                        .reference(replaced.getNoticeNumber()).amount(carried.subtract(excess)).excess(excess)
                        .receivedAt(now).build());
            }
            DemandNoticeStatus from = replaced.getStatus();
            replaced.setStatus(DemandNoticeStatus.SUPERSEDED);
            replaced.setSupersededBy(notice);
            replaced.setClosedAt(now);
            replaced.setClosedReason("Replaced by revised notice " + notice.getNoticeNumber());
            support.record(replaced, DemandNoticeAction.SUPERSEDED, from, "Replaced by " + notice.getNoticeNumber(), by);
        }
        noticeRepository.save(notice);
        storeDocument(notice, now);
        support.record(notice, DemandNoticeAction.ISSUED, DemandNoticeStatus.APPROVED, notice.getNoticeNumber(), by);
        support.refreshStatus(notice, by);
        log.info("Demand notice {} issued by {}", notice.getNoticeNumber(), notice.getIssuedByName());

        notifier.send(notice, (replaced == null ? "A demand notice has been issued to you" : "A revised demand notice has been issued to you"),
                "Demand notice " + notice.getNoticeNumber() + " has been issued to you"
                        + (replaced == null ? "" : ", replacing notice " + replaced.getNoticeNumber())
                        + ". Sign in to the portal to view it, pay it or object to it. The payment and objection periods "
                        + "run from the date it is served on you.",
                notice.getStatus().name(), "#003366", null);
        return staffView(notice);
    }

    /** Records how and when the notice reached the payer; the payment and objection periods run from that day. */
    @Transactional
    public DemandNoticeResponse recordService(Long id, ServiceRequest request) {
        User by = support.requireCurrentUser();
        DemandNotice notice = support.lock(id);
        if (!DemandNoticeSupport.LIVE.contains(notice.getStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "Only an issued notice that is still owed can be served");
        }
        if (notice.getServedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "Service of this notice has already been recorded");
        }
        LocalDateTime servedAt = request.servedAt();
        if (servedAt.isAfter(LocalDateTime.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The date of service cannot be in the future");
        }
        if (servedAt.isBefore(notice.getIssuedAt())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The date of service cannot be before the notice was issued");
        }
        if (request.method() == ServiceMethod.EMAIL && (notice.getPayerEmail() == null || notice.getPayerEmail().isBlank())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The payer has no email address on the notice");
        }
        if (request.method() != ServiceMethod.EMAIL && request.method() != ServiceMethod.PERSONAL
                && DemandNoticeSupport.optional(request.proof()) == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Give the proof of service (tracking number, waybill, photo or acknowledgement reference)");
        }
        notice.setServedAt(servedAt);
        notice.setServiceMethod(request.method());
        notice.setServedTo(request.servedTo().trim());
        notice.setServedBy(Optional.ofNullable(DemandNoticeSupport.optional(request.servedBy())).orElse(DemandNoticeSupport.displayName(by)));
        notice.setServiceProof(DemandNoticeSupport.optional(request.proof()));
        notice.setServiceRecordedBy(DemandNoticeSupport.displayName(by));
        LocalDate served = servedAt.toLocalDate();
        notice.setDueDate(served.plusDays(properties.getPaymentWindowDays()));
        notice.setObjectionDeadline(served.plusDays(properties.getObjectionWindowDays()));
        DemandNoticeStatus from = notice.getStatus();
        support.refreshStatus(notice, by);
        support.record(notice, DemandNoticeAction.SERVED, from, request.method() + " to " + notice.getServedTo()
                + " on " + served + "; due " + notice.getDueDate() + ", objections by " + notice.getObjectionDeadline(), by);
        return staffView(notice);
    }

    // --- revising ---

    /** Starts a revision of an issued notice. Nothing changes for the payer until the revision is approved and issued. */
    @Transactional
    public DemandNoticeResponse revise(Long id, RevisionRequest request) {
        User by = support.requireCurrentUser();
        DemandNotice original = support.lock(id);
        rules.requireRevisable(original);
        List<DemandNoticeLineRequest> lines = request.lines() == null || request.lines().isEmpty()
                ? original.getLines().stream().map(l -> new DemandNoticeLineRequest(l.getMda().getId(), l.getRevenueHead().getId(),
                        l.getDescription(), l.getLegalBasis(), l.getPeriodFrom(), l.getPeriodTo(), l.getPrincipal(),
                        l.getPenalty(), l.getInterest())).toList()
                : request.lines();
        DemandNotice revision = DemandNotice.builder().type(original.getType()).status(DemandNoticeStatus.DRAFT)
                .payer(original.getPayer()).revisionOf(original).revisionNumber(original.getRevisionNumber() + 1)
                .revisionReason(request.reason().trim()).notes(original.getNotes())
                .createdById(by.getId()).createdByName(DemandNoticeSupport.displayName(by)).createdAt(LocalDateTime.now())
                .build();
        fill(revision, original.getBusiness() == null ? null : original.getBusiness().getId(), original.getPayerAddress(),
                original.getNotes(), lines);
        noticeRepository.save(revision);
        support.record(revision, DemandNoticeAction.CREATED, null, "Revision " + revision.getRevisionNumber() + " of "
                + original.getNoticeNumber() + ": " + revision.getRevisionReason(), by);
        support.record(original, DemandNoticeAction.REVISION_CREATED, original.getStatus(), revision.getRevisionReason(), by);
        return staffView(revision);
    }

    // --- helpers ---

    DemandNoticeResponse staffView(DemandNotice notice) {
        String sha = documentRepository.findByNoticeId(notice.getId()).map(DemandNoticeDocument::getSha256).orElse(null);
        return DemandNoticeMapper.detail(notice, true, sha, adjustmentRepository.findByNoticeIdOrderByIdDesc(notice.getId()),
                objectionRepository.findByNoticeIdOrderByIdDesc(notice.getId()),
                paymentRepository.findByNoticeIdOrderByReceivedAtAscIdAsc(notice.getId()), rules.staffActions(notice));
    }

    private DemandNotice ownNotice(String noticeNumber) {
        User me = support.requireCurrentUser();
        return noticeRepository.findByNoticeNumber(noticeNumber)
                .filter(n -> n.getPayer().getId().equals(me.getId()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, DemandNoticeSupport.NOT_FOUND));
    }

    private NoticeDocument document(DemandNotice notice) {
        DemandNoticeDocument document = documentRepository.findByNoticeId(notice.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "This notice has not been issued yet"));
        byte[] content = document.getContent();
        String stamp = switch (notice.getStatus()) {
            case CANCELLED -> "CANCELLED";
            case SUPERSEDED -> "REPLACED";
            default -> null;
        };
        if (stamp != null) {
            try {
                content = PermitUtil.stamp(content, stamp);
            } catch (IOException e) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not prepare the document");
            }
        }
        return new NoticeDocument(notice.getNoticeNumber() + ".pdf", content);
    }

    private DemandNotice pendingApproval(Long id) {
        DemandNotice notice = support.lock(id);
        if (notice.getStatus() != DemandNoticeStatus.PENDING_APPROVAL) {
            throw new ApiException(HttpStatus.CONFLICT, "This notice is not waiting for approval");
        }
        return notice;
    }

    private static void decide(DemandNotice notice, DemandNoticeStatus status, String note, User by) {
        notice.setStatus(status);
        notice.setDecidedByName(DemandNoticeSupport.displayName(by));
        notice.setDecidedAt(LocalDateTime.now());
        notice.setDecisionNote(note);
    }

    private void storeDocument(DemandNotice notice, LocalDateTime now) {
        String authority = Optional.ofNullable(DemandNoticeSupport.optional(properties.getAuthorityName()))
                .orElseGet(() -> Optional.ofNullable(brandingService.get().appName()).orElse("State Government"));
        byte[] pdf = DemandNoticePdf.render(notice, new DemandNoticePdf.Terms(authority, properties.getPaymentWindowDays(),
                properties.getObjectionWindowDays(), DemandNoticeSupport.optional(portalUrl)));
        documentRepository.save(DemandNoticeDocument.builder().notice(notice).content(pdf).sha256(sha256(pdf))
                .generatedAt(now).build());
    }

    /** Copies everything printed on the notice from the payer, business, MDAs and revenue items, and checks it. */
    private void fill(DemandNotice notice, Long businessId, String address, String notes, List<DemandNoticeLineRequest> requests) {
        User payer = notice.getPayer();
        BusinessRegistration business = businessId == null ? null : businessRepository.findById(businessId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Business not found"));
        if (business != null && (business.getCreatedBy() == null || !business.getCreatedBy().getId().equals(payer.getId()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That business is not registered to this payer");
        }
        notice.setBusiness(business);
        notice.setPayerName(business != null ? business.getBusinessName() : DemandNoticeSupport.displayName(payer));
        notice.setPayerEmail(business != null && business.getEmail() != null ? business.getEmail() : payer.getEmail());
        notice.setPayerPhone(business != null && business.getPhone() != null ? business.getPhone() : payer.getPhoneNumber());
        notice.setPayerAbsin(payer.getAbsin());
        String serviceAddress = Optional.ofNullable(DemandNoticeSupport.optional(address))
                .orElseGet(() -> business != null ? DemandNoticeSupport.optional(business.getAddress()) : profileAddress(payer));
        if (serviceAddress == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The payer has no address on record. Enter the address the notice will be served at");
        }
        notice.setPayerAddress(serviceAddress);
        notice.setNotes(DemandNoticeSupport.optional(notes));

        List<DemandNoticeLine> lines = new ArrayList<>();
        int lineNo = 1;
        for (DemandNoticeLineRequest r : requests) {
            if (r.periodTo().isBefore(r.periodFrom())) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Liability " + lineNo + ": the period cannot end before it starts");
            }
            mdaModel mda = mdaRepository.findById(r.mdaId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "MDA not found"));
            RevenueHead head = revenueHeadRepository.findById(r.revenueHeadId())
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Revenue item not found"));
            if (head.getMdas() != null && !head.getMdas().isEmpty()
                    && head.getMdas().stream().noneMatch(m -> m.getId().equals(mda.getId()))) {
                throw new ApiException(HttpStatus.BAD_REQUEST, head.getName() + " is not collected by " + mda.getName());
            }
            lines.add(DemandNoticeLine.builder().notice(notice).lineNo(lineNo++).mda(mda).revenueHead(head)
                    .mdaName(mda.getName()).revenueHeadName(head.getName()).revenueHeadCode(head.getRevenueHeadCode())
                    .description(DemandNoticeSupport.optional(r.description())).legalBasis(r.legalBasis().trim())
                    .periodFrom(r.periodFrom()).periodTo(r.periodTo()).principal(r.principal())
                    .penalty(r.penalty() == null ? BigDecimal.ZERO : r.penalty())
                    .interest(r.interest() == null ? BigDecimal.ZERO : r.interest()).build());
        }
        checkType(notice.getType(), lines);
        checkNoDuplicates(lines);
        notice.getLines().clear();
        notice.getLines().addAll(lines);
    }

    static void checkType(DemandNoticeType type, List<DemandNoticeLine> lines) {
        Set<Long> mdas = lines.stream().map(l -> l.getMda().getId()).collect(Collectors.toSet());
        Set<Long> heads = lines.stream().map(l -> l.getRevenueHead().getId()).collect(Collectors.toSet());
        if (type == DemandNoticeType.STANDARD && mdas.size() > 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A standard notice is for one MDA. Use a consolidated notice for several MDAs");
        }
        if (type == DemandNoticeType.CONSOLIDATED && mdas.size() < 2 && heads.size() < 2) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A consolidated notice must bundle liabilities of at least two MDAs or revenue items");
        }
    }

    /** The same revenue item twice over overlapping periods on one notice would bill it twice. */
    static void checkNoDuplicates(List<DemandNoticeLine> lines) {
        for (int i = 0; i < lines.size(); i++) {
            for (int j = i + 1; j < lines.size(); j++) {
                DemandNoticeLine a = lines.get(i);
                DemandNoticeLine b = lines.get(j);
                if (a.getRevenueHead().getId().equals(b.getRevenueHead().getId())
                        && !a.getPeriodFrom().isAfter(b.getPeriodTo()) && !b.getPeriodFrom().isAfter(a.getPeriodTo())) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Liabilities " + a.getLineNo() + " and " + b.getLineNo()
                            + " bill " + a.getRevenueHeadName() + " for overlapping periods");
                }
            }
        }
    }

    /** Refuses a notice that bills the payer again for a revenue item and period already on another notice. */
    private void checkNotBilledElsewhere(DemandNotice notice) {
        List<Long> exclude = new ArrayList<>(List.of(notice.getId()));
        if (notice.getRevisionOf() != null) {
            exclude.add(notice.getRevisionOf().getId());
        }
        for (DemandNoticeLine line : notice.getLines()) {
            List<Object[]> overlaps = noticeRepository.findOverlaps(notice.getPayer().getId(), exclude, DemandNoticeSupport.BILLING,
                    line.getRevenueHead().getId(), line.getPeriodFrom(), line.getPeriodTo());
            if (!overlaps.isEmpty()) {
                Object[] other = overlaps.get(0);
                throw new ApiException(HttpStatus.CONFLICT, "Liability " + line.getLineNo() + " is already billed to this payer on "
                        + other[0] + " (" + other[1] + ", " + other[2] + " to " + other[3] + "). Revise that notice instead");
            }
        }
    }

    /** A revision cannot bill less than was already paid; a refund needs a concession on the original instead. */
    private static void checkRevisionTotal(DemandNotice notice) {
        if (notice.getRevisionOf() != null && notice.total().compareTo(notice.getRevisionOf().paid()) < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The revised total is less than the " + notice.getRevisionOf().paid()
                    + " already paid on " + notice.getRevisionOf().getNoticeNumber());
        }
    }

    static String profileAddress(User user) {
        String joined = java.util.stream.Stream.of(user.getAddress(), user.getStreet(), user.getCity(), user.getState())
                .filter(part -> part != null && !part.isBlank()).map(String::trim).distinct()
                .collect(Collectors.joining(", "));
        return joined.isEmpty() ? null : joined;
    }

    static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public record NoticeDocument(String fileName, byte[] content) {
    }
}
