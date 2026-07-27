package abdm_nha_grant_access.example.nha_grant.service;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;
import abdm_nha_grant_access.example.nha_grant.dto.ExpenditureResponse;
import abdm_nha_grant_access.example.nha_grant.entity.Expenditure;
import abdm_nha_grant_access.example.nha_grant.entity.States;
import abdm_nha_grant_access.example.nha_grant.enums.ProposalCategory;
import abdm_nha_grant_access.example.nha_grant.repository.IExpenditureRepo;
import abdm_nha_grant_access.example.nha_grant.repository.IstatesRepository;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class ExpenditureService {

    @Autowired
    private IExpenditureRepo expenditureRepo;

    @Autowired
    private IstatesRepository statesRepository;

    @Value("${server.servlet.context-path:}")
    private String contextPath;

    // State Nodal Officer flow: amountExpenditure is the *change* they're adding on top of the
    // current running total for this state+category (must be positive - only State Coord's
    // set-total endpoint below can record a negative change, as a correction).
    @Transactional
    public ExpenditureResponse createExpenditure(Integer stateId, Integer categoryId, BigDecimal amountExpenditure,
                                                  MultipartFile proofDocument) throws IOException {
        States state = validateState(stateId);
        ProposalCategory category = ProposalCategory.fromId(categoryId);
        validateAmount(amountExpenditure);

        BigDecimal change = amountExpenditure;
        BigDecimal existingTotal = latestTotal(state.getId(), category.getId());
        BigDecimal newTotal = existingTotal.add(change);

        Expenditure.ExpenditureBuilder builder = Expenditure.builder()
                .stateId(state.getId())
                .categoryId(category.getId())
                .amountExpenditure(newTotal)
                .changeAmount(change);
        applyProofDocument(builder, proofDocument);

        Expenditure saved = expenditureRepo.save(builder.build());
        return toResponse(saved, state.getName());
    }

    // State Coord flow: amountExpenditure is the exact resulting total for this state+category
    // (not a delta) - the change vs. the current running total is computed and stored, and can
    // come out negative (e.g. correcting a Nodal Officer's over-reported expenditure).
    @Transactional
    public ExpenditureResponse setTotalExpenditure(Integer stateId, Integer categoryId, BigDecimal amountExpenditure,
                                                    MultipartFile proofDocument) throws IOException {
        States state = validateState(stateId);
        ProposalCategory category = ProposalCategory.fromId(categoryId);
        if (amountExpenditure == null) {
            throw new GrantException("amount_expenditure is required");
        }
        if (amountExpenditure.compareTo(BigDecimal.ZERO) < 0) {
            throw new GrantException("amount_expenditure must not be negative");
        }

        BigDecimal existingTotal = latestTotal(state.getId(), category.getId());
        BigDecimal change = amountExpenditure.subtract(existingTotal);

        Expenditure.ExpenditureBuilder builder = Expenditure.builder()
                .stateId(state.getId())
                .categoryId(category.getId())
                .amountExpenditure(amountExpenditure)
                .changeAmount(change);
        applyProofDocument(builder, proofDocument);

        Expenditure saved = expenditureRepo.save(builder.build());
        return toResponse(saved, state.getName());
    }

    private BigDecimal latestTotal(Integer stateId, Integer categoryId) {
        return expenditureRepo.findFirstByStateIdAndCategoryIdOrderByCreatedAtDescIdDesc(stateId, categoryId)
                .map(Expenditure::getAmountExpenditure)
                .orElse(BigDecimal.ZERO);
    }

    public List<ExpenditureResponse> searchExpenditures(Integer stateId, Integer categoryId) {
        Integer normalizedStateId = (stateId != null && stateId == 0) ? null : stateId;
        if (categoryId != null) {
            ProposalCategory.fromId(categoryId);
        }

        List<Expenditure> expenditures = expenditureRepo.search(normalizedStateId, categoryId);
        if (expenditures.isEmpty()) {
            return List.of();
        }
        Map<Integer, String> stateNameById = statesRepository
                .findAllById(expenditures.stream().map(Expenditure::getStateId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(States::getId, States::getName));

        return expenditures.stream()
                .map(e -> toResponse(e, stateNameById.get(e.getStateId())))
                .toList();
    }

    public ExpenditureResponse getExpenditureById(Integer id) {
        Expenditure expenditure = findOrThrow(id);
        String stateName = statesRepository.findById(expenditure.getStateId()).map(States::getName).orElse(null);
        return toResponse(expenditure, stateName);
    }

    @Transactional
    public ExpenditureResponse updateExpenditure(Integer id, Integer stateId, Integer categoryId,
                                                  BigDecimal amountExpenditure, MultipartFile proofDocument)
            throws IOException {
        Expenditure expenditure = findOrThrow(id);

        States state = null;
        if (stateId != null) {
            state = validateState(stateId);
            expenditure.setStateId(state.getId());
        }
        if (categoryId != null) {
            expenditure.setCategoryId(ProposalCategory.fromId(categoryId).getId());
        }
        if (amountExpenditure != null) {
            validateAmount(amountExpenditure);
            expenditure.setAmountExpenditure(amountExpenditure);
        }
        if (proofDocument != null && !proofDocument.isEmpty()) {
            Expenditure.ExpenditureBuilder builder = Expenditure.builder();
            applyProofDocument(builder, proofDocument);
            Expenditure withDoc = builder.build();
            expenditure.setProofDocumentName(withDoc.getProofDocumentName());
            expenditure.setProofDocumentContentType(withDoc.getProofDocumentContentType());
            expenditure.setProofDocumentData(withDoc.getProofDocumentData());
        }

        Expenditure saved = expenditureRepo.save(expenditure);
        String stateName = state != null ? state.getName()
                : statesRepository.findById(saved.getStateId()).map(States::getName).orElse(null);
        return toResponse(saved, stateName);
    }

    @Transactional
    public void deleteExpenditure(Integer id) {
        Expenditure expenditure = findOrThrow(id);
        expenditureRepo.delete(expenditure);
    }

    public Expenditure getProofDocument(Integer id) {
        Expenditure expenditure = findOrThrow(id);
        if (expenditure.getProofDocumentData() == null) {
            throw new GrantException("No proof document has been uploaded for expenditure " + id);
        }
        return expenditure;
    }

    private Expenditure findOrThrow(Integer id) {
        if (id == null) {
            throw new GrantException("id is required");
        }
        return expenditureRepo.findById(id)
                .orElseThrow(() -> new GrantException("Expenditure not found for id " + id));
    }

    private States validateState(Integer stateId) {
        if (stateId == null) {
            throw new GrantException("state_id is required");
        }
        return statesRepository.findById(stateId)
                .orElseThrow(() -> new GrantException("state_id " + stateId + " does not exist"));
    }

    private void validateAmount(BigDecimal amountExpenditure) {
        if (amountExpenditure == null) {
            throw new GrantException("amount_expenditure is required");
        }
        if (amountExpenditure.compareTo(BigDecimal.ZERO) <= 0) {
            throw new GrantException("amount_expenditure must be greater than 0");
        }
    }

    private void applyProofDocument(Expenditure.ExpenditureBuilder builder, MultipartFile proofDocument)
            throws IOException {
        if (proofDocument == null || proofDocument.isEmpty()) {
            return;
        }
        String name = proofDocument.getOriginalFilename();
        if (name == null || name.isBlank()) {
            throw new GrantException("Uploaded proof document must have a file name");
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            throw new GrantException("File '" + name + "' has no file extension");
        }
        String extension = name.substring(dot + 1).toLowerCase();
        if (!FileStorageService.ALLOWED_EXTENSIONS.contains(extension)) {
            throw new GrantException("File '" + name + "' has an unsupported type. Allowed: "
                    + FileStorageService.ALLOWED_EXTENSIONS);
        }
        builder.proofDocumentName(name)
                .proofDocumentContentType(proofDocument.getContentType())
                .proofDocumentData(proofDocument.getBytes());
    }

    private ExpenditureResponse toResponse(Expenditure e, String stateName) {
        ProposalCategory category = ProposalCategory.fromId(e.getCategoryId());
        return ExpenditureResponse.builder()
                .id(e.getId())
                .stateId(e.getStateId())
                .stateName(stateName)
                .categoryId(category.getId())
                .categoryLabel(category.getLabel())
                .amountExpenditure(e.getAmountExpenditure())
                .changeAmount(e.getChangeAmount())
                .proofDocumentName(e.getProofDocumentName())
                .hasProofDocument(e.getProofDocumentData() != null)
                .proofDocumentUrl(e.getProofDocumentData() != null
                        ? contextPath + "/expenditure/" + e.getId() + "/proof-document" : null)
                .createdAt(e.getCreatedAt())
                .updatedAt(e.getUpdatedAt())
                .build();
    }
}
