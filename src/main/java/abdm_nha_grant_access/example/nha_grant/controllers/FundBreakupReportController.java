package abdm_nha_grant_access.example.nha_grant.controllers;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;
import abdm_nha_grant_access.example.nha_grant.dto.Error;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupSummary;
import abdm_nha_grant_access.example.nha_grant.dto.SuccessResponse;
import abdm_nha_grant_access.example.nha_grant.entity.FundBreakupReportFile;
import abdm_nha_grant_access.example.nha_grant.service.FundBreakupReportService;
import abdm_nha_grant_access.example.nha_grant.service.StateFundBreakupService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/fund-breakup")
@Slf4j
public class FundBreakupReportController {

    @Autowired
    private FundBreakupReportService fundBreakupReportService;

    @Autowired
    private StateFundBreakupService stateFundBreakupService;

    @PostMapping("/upload")
    public ResponseEntity<?> uploadReport(
            @RequestParam("file") MultipartFile file,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam("financialYear") String financialYear,
            @RequestParam("quarter") String quarter) {
        try {
            FundBreakupReportService.UploadResult result =
                    fundBreakupReportService.uploadReport(file, date, financialYear, quarter);

            String message = "Uploaded successfully. "
                    + " state record(s) saved for date " + date;

            return ResponseEntity.ok(new SuccessResponse(message));
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Upload failed", e.getMessage()));
        }
    }

    @GetMapping("/download-latest")
    public ResponseEntity<?> downloadLatest() {
        try {
            FundBreakupReportFile file = fundBreakupReportService.getLatestFile();
            MediaType mediaType = file.getContentType() != null
                    ? MediaType.parseMediaType(file.getContentType())
                    : MediaType.APPLICATION_OCTET_STREAM;
            HttpHeaders headers = new HttpHeaders();
            headers.setContentDisposition(ContentDisposition.attachment().filename(file.getFileName()).build());
            return ResponseEntity.ok()
                    .headers(headers)
                    .contentType(mediaType)
                    .body(file.getFileData());
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Download failed", e.getMessage()));
        }
    }

    // Sourced from state_fund_breakup (the live, directly-editable feature - see
    // StateFundBreakupService) rather than the excel-upload-based fund_breakup_report table.
    @GetMapping("/summary")
    public ResponseEntity<?> getSummary(
            @RequestParam("states") List<Integer> states,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(value = "endDate", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        try {
            List<StateFundBreakupSummary> summary = stateFundBreakupService
                    .getSummary(states, startDate, endDate);
            return ResponseEntity.ok(summary);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Failed to fetch summary", e.getMessage()));
        }
    }

    // Sourced from state_fund_breakup - see getSummary above.
    @GetMapping("/latest-two-days")
    public ResponseEntity<?> getLatestTwoDays(
            @RequestParam("states") List<Integer> states,
            @RequestParam(value = "sumStates", required = false, defaultValue = "false") boolean sumStates) {
        try {
            List<StateFundBreakupSummary> summary = stateFundBreakupService
                    .getLatestTwoDaysSummary(states, sumStates);
            return ResponseEntity.ok(summary);
        } catch (GrantException e) {
            return ResponseEntity.badRequest().body(new Error("Validation failed", e.getMessage()));
        } catch (Exception e) {
            log.error(e.toString());
            return ResponseEntity.internalServerError().body(new Error("Failed to fetch latest two days summary", e.getMessage()));
        }
    }
}
