package abdm_nha_grant_access.example.nha_grant.controllers;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;
import abdm_nha_grant_access.example.nha_grant.dto.Error;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupBulkUpdateRequest;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupResponse;
import abdm_nha_grant_access.example.nha_grant.entity.StateFundBreakup;
import abdm_nha_grant_access.example.nha_grant.service.StateFundBreakupService;
import jakarta.validation.Valid;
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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

// Live, directly-editable per-state HR / IEC-CB / Admin fund breakup. Replaces the old
// "upload a Fund Breakups excel" workflow (see FundBreakupReportController) - state coord /
// state coord finance / state nodal officer users edit the figures straight through this API
// instead, and the 12 fields (3 sub-domain totals x released/expenditure/balance, plus the
// grand totals) are recalculated on every update. Each update inserts a new history row rather
// than overwriting the previous one; GET always returns the latest row per state.
// POST here is the State Nodal Officer flow (expenditure changes only); POST /edit is the State
// Coord flow (exact absolute values for any of the 6 fields, change computed automatically).
@RestController
@RequestMapping("/state-fund-breakup")
@Slf4j
public class StateFundBreakupController {

    @Autowired
    private StateFundBreakupService stateFundBreakupService;

    @GetMapping
    public ResponseEntity<?> getFundBreakups(
            @RequestParam(value = "state_id", required = false) List<Integer> stateIds) {
        try {
            List<StateFundBreakupResponse> result = stateFundBreakupService.getFundBreakups(stateIds);
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Failed to fetch fund breakup", e.getMessage()));
        }
    }

    // State Nodal Officer: each *Expenditure field is a change/delta to add to the running
    // total (must not be negative). Released fields are rejected here - use POST /edit instead.
    @PostMapping
    @PreAuthorize("@accessGuard.canAccessStates(#request.updates.![stateId])")
    public ResponseEntity<?> updateFundBreakups(@P("request") @Valid @RequestBody StateFundBreakupBulkUpdateRequest request) {
        try {
            List<StateFundBreakupResponse> result =
                    stateFundBreakupService.updateFundBreakups(request.getUpdates());
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Update failed", e.getMessage()));
        }
    }

    // State Coord: each field supplied (released and/or expenditure, for any sub-domain) is the
    // exact new absolute value - the change vs. the current running total is computed and
    // stored automatically, and can be negative (a correction).
    @PostMapping("/edit")
    @PreAuthorize("@accessGuard.canAccessStates(#request.updates.![stateId])")
    public ResponseEntity<?> updateFundBreakupsAbsolute(@P("request") @Valid @RequestBody StateFundBreakupBulkUpdateRequest request) {
        try {
            List<StateFundBreakupResponse> result =
                    stateFundBreakupService.updateFundBreakupsAbsolute(request.getUpdates());
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Update failed", e.getMessage()));
        }
    }

    // State Nodal Officer flow for a single state: same semantics as POST above (each
    // *_expenditure param is a change/delta to add to the running total, must not be negative),
    // but additionally accepts an optional proof document per sub-domain (HR / IEC-CB / Admin),
    // stored inline in the DB. This is the endpoint the "record expenditure" UI should call when
    // it wants to attach evidence for one or more of the three figures being recorded.
    @PostMapping(value = "/record", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@accessGuard.canAccessState(#stateId)")
    public ResponseEntity<?> recordExpenditureWithProof(
            @P("stateId") @RequestParam("state_id") Integer stateId,
            @RequestParam(value = "hr_expenditure", required = false) BigDecimal hrExpenditure,
            @RequestParam(value = "hrProof", required = false) MultipartFile hrProof,
            @RequestParam(value = "iec_cb_expenditure", required = false) BigDecimal iecCbExpenditure,
            @RequestParam(value = "iecCbProof", required = false) MultipartFile iecCbProof,
            @RequestParam(value = "admin_expenditure", required = false) BigDecimal adminExpenditure,
            @RequestParam(value = "adminProof", required = false) MultipartFile adminProof) {
        try {
            StateFundBreakupResponse result = stateFundBreakupService.recordExpenditureWithProof(
                    stateId, hrExpenditure, hrProof, iecCbExpenditure, iecCbProof, adminExpenditure, adminProof);
            return ResponseEntity.ok(result);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Update failed", e.getMessage()));
        }
    }

    @GetMapping("/{id}/hr-proof-document")
    public ResponseEntity<?> downloadHrProofDocument(@PathVariable Integer id) {
        try {
            StateFundBreakup entity = stateFundBreakupService.getHrProofDocument(id);
            return proofDocumentResponse(entity.getHrProofDocumentName(), entity.getHrProofDocumentContentType(),
                    entity.getHrProofDocumentData());
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Download failed", e.getMessage()));
        }
    }

    @GetMapping("/{id}/iec-cb-proof-document")
    public ResponseEntity<?> downloadIecCbProofDocument(@PathVariable Integer id) {
        try {
            StateFundBreakup entity = stateFundBreakupService.getIecCbProofDocument(id);
            return proofDocumentResponse(entity.getIecCbProofDocumentName(), entity.getIecCbProofDocumentContentType(),
                    entity.getIecCbProofDocumentData());
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Download failed", e.getMessage()));
        }
    }

    @GetMapping("/{id}/admin-proof-document")
    public ResponseEntity<?> downloadAdminProofDocument(@PathVariable Integer id) {
        try {
            StateFundBreakup entity = stateFundBreakupService.getAdminProofDocument(id);
            return proofDocumentResponse(entity.getAdminProofDocumentName(), entity.getAdminProofDocumentContentType(),
                    entity.getAdminProofDocumentData());
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Download failed", e.getMessage()));
        }
    }

    private ResponseEntity<?> proofDocumentResponse(String fileName, String contentType, byte[] data) {
        MediaType mediaType = contentType != null
                ? MediaType.parseMediaType(contentType) : MediaType.APPLICATION_OCTET_STREAM;
        HttpHeaders headers = new HttpHeaders();
        headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
        return ResponseEntity.ok().headers(headers).contentType(mediaType).body(data);
    }

    // Generates an .xlsx in the same layout as the original "ABDM Fund Breakups sample.xlsx"
    // upload format, populated with every state's latest state_fund_breakup row.
    @GetMapping("/download")
    public ResponseEntity<?> downloadExcel() {
        try {
            byte[] fileBytes = stateFundBreakupService.exportToExcel();
            String fileName = "ABDM_Fund_Breakups_"
                    + LocalDate.now().format(DateTimeFormatter.ISO_DATE) + ".xlsx";
            HttpHeaders headers = new HttpHeaders();
            headers.setContentDisposition(ContentDisposition.attachment().filename(fileName).build());
            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(fileBytes);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Download failed", e.getMessage()));
        }
    }
}
