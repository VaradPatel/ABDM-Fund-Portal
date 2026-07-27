package abdm_nha_grant_access.example.nha_grant.controllers;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;
import abdm_nha_grant_access.example.nha_grant.dto.Error;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupBulkUpdateRequest;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupResponse;
import abdm_nha_grant_access.example.nha_grant.service.StateFundBreakupService;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
    public ResponseEntity<?> updateFundBreakups(@Valid @RequestBody StateFundBreakupBulkUpdateRequest request) {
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
    public ResponseEntity<?> updateFundBreakupsAbsolute(@Valid @RequestBody StateFundBreakupBulkUpdateRequest request) {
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
