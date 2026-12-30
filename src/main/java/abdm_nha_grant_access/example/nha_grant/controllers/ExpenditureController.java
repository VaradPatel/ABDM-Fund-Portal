package abdm_nha_grant_access.example.nha_grant.controllers;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;
import abdm_nha_grant_access.example.nha_grant.dto.Error;
import abdm_nha_grant_access.example.nha_grant.dto.ExpenditureResponse;
import abdm_nha_grant_access.example.nha_grant.dto.SuccessResponse;
import abdm_nha_grant_access.example.nha_grant.entity.Expenditure;
import abdm_nha_grant_access.example.nha_grant.service.ExpenditureService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.method.P;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/expenditure")
@Slf4j
public class ExpenditureController {

    @Autowired
    private ExpenditureService expenditureService;

    // State Nodal Officer flow: amount_expenditure is the *change* being added to the current
    // running total for this state+category (must be positive). See POST /set-total below for
    // the State Coord flow, which takes the exact resulting total instead.
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accessGuard.canAccessState(#stateId)")
    public ResponseEntity<?> createExpenditure(
            @P("stateId") @RequestParam("state_id") Integer stateId,
            @RequestParam("category_id") Integer categoryId,
            @RequestParam("amount_expenditure") BigDecimal amountExpenditure,
            @RequestParam(value = "proofDocument", required = false) MultipartFile proofDocument) {
        try {
            ExpenditureResponse result =
                    expenditureService.createExpenditure(stateId, categoryId, amountExpenditure, proofDocument);
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Create failed", e.getMessage()));
        }
    }

    // State Coord flow: amount_expenditure is the exact resulting total for this state+category
    // (not a delta) - the change vs. the current running total is computed and stored, and can
    // be negative (e.g. correcting a Nodal Officer's over-reported expenditure).
    @PostMapping(value = "/set-total", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accessGuard.canAccessState(#stateId)")
    public ResponseEntity<?> setTotalExpenditure(
            @P("stateId") @RequestParam("state_id") Integer stateId,
            @RequestParam("category_id") Integer categoryId,
            @RequestParam("amount_expenditure") BigDecimal amountExpenditure,
            @RequestParam(value = "proofDocument", required = false) MultipartFile proofDocument) {
        try {
            ExpenditureResponse result =
                    expenditureService.setTotalExpenditure(stateId, categoryId, amountExpenditure, proofDocument);
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Create failed", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<?> getExpenditures(
            @RequestParam(value = "state_id", required = false) Integer stateId,
            @RequestParam(value = "category_id", required = false) Integer categoryId) {
        try {
            List<ExpenditureResponse> results = expenditureService.searchExpenditures(stateId, categoryId);
            return ResponseEntity.ok(results);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Failed to fetch expenditures", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getExpenditureById(@PathVariable Integer id) {
        try {
            return ResponseEntity.ok(expenditureService.getExpenditureById(id));
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Failed to fetch expenditure", e.getMessage()));
        }
    }

    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> updateExpenditure(
            @PathVariable Integer id,
            @RequestParam(value = "state_id", required = false) Integer stateId,
            @RequestParam(value = "category_id", required = false) Integer categoryId,
            @RequestParam(value = "amount_expenditure", required = false) BigDecimal amountExpenditure,
            @RequestParam(value = "proofDocument", required = false) MultipartFile proofDocument) {
        try {
            ExpenditureResponse result = expenditureService.updateExpenditure(
                    id, stateId, categoryId, amountExpenditure, proofDocument);
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Update failed", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteExpenditure(@PathVariable Integer id) {
        try {
            expenditureService.deleteExpenditure(id);
            return ResponseEntity.ok(new SuccessResponse("Expenditure deleted successfully"));
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Delete failed", e.getMessage()));
        }
    }

    @GetMapping("/{id}/proof-document")
    public ResponseEntity<?> downloadProofDocument(@PathVariable Integer id) {
        try {
            Expenditure expenditure = expenditureService.getProofDocument(id);
            MediaType mediaType = expenditure.getProofDocumentContentType() != null
                    ? MediaType.parseMediaType(expenditure.getProofDocumentContentType())
                    : MediaType.APPLICATION_OCTET_STREAM;
            HttpHeaders headers = new HttpHeaders();
            headers.setContentDisposition(
                    ContentDisposition.attachment()
                            .filename(expenditure.getProofDocumentName())
                            .build());
            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(mediaType)
                    .body(expenditure.getProofDocumentData());
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Download failed", e.getMessage()));
        }
    }
}
