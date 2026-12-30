package abdm_nha_grant_access.example.nha_grant.service;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;
import abdm_nha_grant_access.example.nha_grant.dto.FundBreakupSnapshot;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupResponse;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupSummary;
import abdm_nha_grant_access.example.nha_grant.dto.StateFundBreakupUpdateItem;
import abdm_nha_grant_access.example.nha_grant.entity.StateFundBreakup;
import abdm_nha_grant_access.example.nha_grant.entity.States;
import abdm_nha_grant_access.example.nha_grant.repository.IStateFundBreakupRepo;
import abdm_nha_grant_access.example.nha_grant.repository.IstatesRepository;
import jakarta.transaction.Transactional;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class StateFundBreakupService {

    @Autowired
    private IStateFundBreakupRepo fundBreakupRepo;

    @Autowired
    private IstatesRepository statesRepository;

    @Value("${server.servlet.context-path:}")
    private String contextPath;

    public List<StateFundBreakupResponse> getFundBreakups(List<Integer> stateIds) {
        List<States> targetStates = resolveStates(stateIds);
        List<Integer> ids = targetStates.stream().map(States::getId).toList();

        Map<Integer, StateFundBreakup> byStateId = fundBreakupRepo.findLatestByStateIdIn(ids).stream()
                .collect(Collectors.toMap(StateFundBreakup::getStateId, f -> f));

        return targetStates.stream()
                .map(s -> toResponse(s, byStateId.get(s.getId())))
                .toList();
    }

    // Builds an .xlsx matching the layout of the original "ABDM Fund Breakups sample.xlsx"
    // upload format (see FundBreakupReportService.parseAndValidate for the column-detection
    // logic this mirrors), populated with every state's latest state_fund_breakup row instead
    // of an uploaded report. "Name of Institution" is left blank - that data was only ever
    // parsed from uploaded excels and never persisted, so there's nothing to export for it.
    public byte[] exportToExcel() throws IOException {
        List<StateFundBreakupResponse> rows = getFundBreakups(null);

        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Main");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setAlignment(HorizontalAlignment.CENTER);

            Row groupRow = sheet.createRow(0);
            setStringCell(groupRow, 5, "HR", headerStyle);
            setStringCell(groupRow, 8, "IEC-CB", headerStyle);
            setStringCell(groupRow, 11, "Admin", headerStyle);
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 5, 7));
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 8, 10));
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 11, 13));

            String[] headers = {
                    "Name of Institution", "State", "Total Fund- Released", "Total Expenditure by State", "Balance",
                    "HR Released", "HR Expenditure", "HR Balance",
                    "IEC-CB Released", "IEC-CB Expenditure", "IEC-CB Balance",
                    "Admin Released", "Admin Expenditure", "Admin Balance"
            };
            Row headerRow = sheet.createRow(1);
            for (int i = 0; i < headers.length; i++) {
                setStringCell(headerRow, i, headers[i], headerStyle);
            }

            int rowIndex = 2;
            for (StateFundBreakupResponse r : rows) {
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0);
                row.createCell(1).setCellValue(r.getStateName());
                row.createCell(2).setCellValue(toDouble(r.getTotalReleased()));
                row.createCell(3).setCellValue(toDouble(r.getTotalExpenditure()));
                row.createCell(4).setCellValue(toDouble(r.getTotalBalance()));
                row.createCell(5).setCellValue(toDouble(r.getHrReleased()));
                row.createCell(6).setCellValue(toDouble(r.getHrExpenditure()));
                row.createCell(7).setCellValue(toDouble(r.getHrBalance()));
                row.createCell(8).setCellValue(toDouble(r.getIecCbReleased()));
                row.createCell(9).setCellValue(toDouble(r.getIecCbExpenditure()));
                row.createCell(10).setCellValue(toDouble(r.getIecCbBalance()));
                row.createCell(11).setCellValue(toDouble(r.getAdminReleased()));
                row.createCell(12).setCellValue(toDouble(r.getAdminExpenditure()));
                row.createCell(13).setCellValue(toDouble(r.getAdminBalance()));
            }

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        }
    }

    private void setStringCell(Row row, int index, String value, CellStyle style) {
        Cell cell = row.createCell(index);
        cell.setCellValue(value);
        cell.setCellStyle(style);
    }

    private double toDouble(BigDecimal value) {
        return value == null ? 0 : value.doubleValue();
    }

    // Day-by-day view over the append-only history: for each requested state, one snapshot per
    // calendar day in [startDate, endDate], using that day's latest update (or empty if the
    // state had no update that day). Replaces the old FundBreakupReportService.getSummary,
    // which read from the excel-upload-based fund_breakup_report table instead.
    public List<StateFundBreakupSummary> getSummary(List<Integer> stateIds, LocalDate startDate, LocalDate endDate) {
        if (startDate == null) {
            throw new GrantException("start_date is required");
        }
        LocalDate effectiveEndDate = endDate != null ? endDate : startDate;
        if (effectiveEndDate.isBefore(startDate)) {
            throw new GrantException("end_date must not be before start_date");
        }

        List<States> targetStates = resolveStates(stateIds);
        List<Integer> ids = targetStates.stream().map(States::getId).toList();

        List<StateFundBreakup> rows =
                fundBreakupRepo.findLatestPerDayByStateIdInAndDateBetween(ids, startDate, effectiveEndDate);
        Map<Integer, Map<LocalDate, StateFundBreakup>> byStateAndDate = groupByStateAndDate(rows);

        List<LocalDate> dateRange = new ArrayList<>();
        for (LocalDate date = startDate; !date.isAfter(effectiveEndDate); date = date.plusDays(1)) {
            dateRange.add(date);
        }

        List<StateFundBreakupSummary> summaries = new ArrayList<>();
        for (States state : targetStates) {
            Map<LocalDate, StateFundBreakup> dateMap = byStateAndDate.getOrDefault(state.getId(), Map.of());
            summaries.add(StateFundBreakupSummary.builder()
                    .stateId(state.getId())
                    .stateName(state.getName())
                    .data(dateRange.stream().map(d -> toSnapshot(d, dateMap.get(d))).toList())
                    .build());
        }
        return summaries;
    }

    // Finds the 2 most recent calendar days with any update for the requested states, then
    // returns one snapshot per day, either per-state or summed across all requested states.
    // Replaces the old FundBreakupReportService.getLatestTwoDaysSummary.
    public List<StateFundBreakupSummary> getLatestTwoDaysSummary(List<Integer> stateIds, boolean sumStates) {
        List<States> targetStates = resolveStates(stateIds);
        List<Integer> ids = targetStates.stream().map(States::getId).toList();

        if (!sumStates) {
            // Per-state view: each state gets its own 2 most recent calendar days, whichever
            // dates those may be, rather than every state being forced onto one shared pair of
            // dates (which showed as null for states last updated on a different day).
            List<StateFundBreakup> rows = fundBreakupRepo.findLatestTwoDaysPerStateIn(ids);
            Map<Integer, Map<LocalDate, StateFundBreakup>> byStateAndDate = groupByStateAndDate(rows);

            List<StateFundBreakupSummary> summaries = new ArrayList<>();
            for (States state : targetStates) {
                Map<LocalDate, StateFundBreakup> dateMap = byStateAndDate.getOrDefault(state.getId(), Map.of());
                List<LocalDate> stateDates = dateMap.keySet().stream().sorted().toList();
                summaries.add(StateFundBreakupSummary.builder()
                        .stateId(state.getId())
                        .stateName(state.getName())
                        .data(stateDates.stream().map(d -> toSnapshot(d, dateMap.get(d))).toList())
                        .build());
            }
            return summaries;
        }

        List<LocalDate> latestDates = fundBreakupRepo.findDistinctDatesByStateIdInOrderByDateDesc(ids).stream()
                .map(java.sql.Date::toLocalDate)
                .limit(2)
                .sorted()
                .toList();

        if (latestDates.isEmpty()) {
            return List.of();
        }

        // Each state contributes its own 2 most recent calendar days (whichever dates those may
        // be for that state), not the shared pair of dates in `latestDates` - a state last
        // updated on a different day would otherwise contribute nothing to that day's sum.
        // `latestDates` is used only to label the 2 rows in the response ("most recent" /
        // "second most recent" across all requested states).
        List<StateFundBreakup> rows = fundBreakupRepo.findLatestTwoDaysPerStateIn(ids);
        Map<Integer, Map<LocalDate, StateFundBreakup>> byStateAndDate = groupByStateAndDate(rows);

        List<StateFundBreakup> mostRecentPerState = new ArrayList<>();
        List<StateFundBreakup> secondMostRecentPerState = new ArrayList<>();
        for (Integer stateId : ids) {
            List<LocalDate> stateDates = byStateAndDate.getOrDefault(stateId, Map.of()).keySet().stream()
                    .sorted()
                    .toList();
            if (!stateDates.isEmpty()) {
                mostRecentPerState.add(byStateAndDate.get(stateId).get(stateDates.get(stateDates.size() - 1)));
            }
            if (stateDates.size() > 1) {
                secondMostRecentPerState.add(byStateAndDate.get(stateId).get(stateDates.get(stateDates.size() - 2)));
            }
        }

        List<FundBreakupSnapshot> summed = new ArrayList<>();
        if (latestDates.size() > 1) {
            summed.add(sumSnapshot(latestDates.get(0), secondMostRecentPerState));
        }
        summed.add(sumSnapshot(latestDates.get(latestDates.size() - 1), mostRecentPerState));

        return List.of(StateFundBreakupSummary.builder()
                .stateId(null)
                .stateName("ALL")
                .data(summed)
                .build());
    }

    private FundBreakupSnapshot sumSnapshot(LocalDate date, List<StateFundBreakup> entities) {
        BigDecimal totalReleased = BigDecimal.ZERO, totalExpenditure = BigDecimal.ZERO, totalBalance = BigDecimal.ZERO;
        BigDecimal hrReleased = BigDecimal.ZERO, hrExpenditure = BigDecimal.ZERO, hrBalance = BigDecimal.ZERO;
        BigDecimal iecCbReleased = BigDecimal.ZERO, iecCbExpenditure = BigDecimal.ZERO, iecCbBalance = BigDecimal.ZERO;
        BigDecimal adminReleased = BigDecimal.ZERO, adminExpenditure = BigDecimal.ZERO, adminBalance = BigDecimal.ZERO;
        for (StateFundBreakup e : entities) {
            totalReleased = totalReleased.add(e.getTotalReleased());
            totalExpenditure = totalExpenditure.add(e.getTotalExpenditure());
            totalBalance = totalBalance.add(e.getTotalBalance());
            hrReleased = hrReleased.add(e.getHrReleased());
            hrExpenditure = hrExpenditure.add(e.getHrExpenditure());
            hrBalance = hrBalance.add(e.getHrBalance());
            iecCbReleased = iecCbReleased.add(e.getIecCbReleased());
            iecCbExpenditure = iecCbExpenditure.add(e.getIecCbExpenditure());
            iecCbBalance = iecCbBalance.add(e.getIecCbBalance());
            adminReleased = adminReleased.add(e.getAdminReleased());
            adminExpenditure = adminExpenditure.add(e.getAdminExpenditure());
            adminBalance = adminBalance.add(e.getAdminBalance());
        }
        return FundBreakupSnapshot.builder()
                .reportDate(date)
                .totalFundReleased(totalReleased)
                .totalExpenditure(totalExpenditure)
                .totalBalance(totalBalance)
                .hrFundReleased(hrReleased)
                .hrExpenditure(hrExpenditure)
                .hrBalance(hrBalance)
                .iecCbFundReleased(iecCbReleased)
                .iecCbExpenditure(iecCbExpenditure)
                .iecCbBalance(iecCbBalance)
                .adminFundReleased(adminReleased)
                .adminExpenditure(adminExpenditure)
                .adminBalance(adminBalance)
                .build();
    }

    private Map<Integer, Map<LocalDate, StateFundBreakup>> groupByStateAndDate(List<StateFundBreakup> rows) {
        return rows.stream().collect(Collectors.groupingBy(StateFundBreakup::getStateId,
                Collectors.toMap(e -> e.getCreatedAt().toLocalDate(), e -> e, (a, b) -> a)));
    }

    private FundBreakupSnapshot toSnapshot(LocalDate date, StateFundBreakup e) {
        if (e == null) {
            return FundBreakupSnapshot.builder().reportDate(date).build();
        }
        return FundBreakupSnapshot.builder()
                .reportDate(date)
                .totalFundReleased(e.getTotalReleased())
                .totalExpenditure(e.getTotalExpenditure())
                .totalBalance(e.getTotalBalance())
                .hrFundReleased(e.getHrReleased())
                .hrExpenditure(e.getHrExpenditure())
                .hrBalance(e.getHrBalance())
                .iecCbFundReleased(e.getIecCbReleased())
                .iecCbExpenditure(e.getIecCbExpenditure())
                .iecCbBalance(e.getIecCbBalance())
                .adminFundReleased(e.getAdminReleased())
                .adminExpenditure(e.getAdminExpenditure())
                .adminBalance(e.getAdminBalance())
                .build();
    }

    // State Nodal Officer flow: each *Expenditure field supplied is a *change* to add to the
    // current running total (must not be negative - only State Coord's /edit endpoint below can
    // move a value down). Applies every entry in the bulk update in one transaction (all-or-nothing),
    // then returns the recalculated record for each state touched.
    @Transactional
    public List<StateFundBreakupResponse> updateFundBreakups(List<StateFundBreakupUpdateItem> updates) {
        if (updates == null || updates.isEmpty()) {
            throw new GrantException("updates is required and must contain at least one entry");
        }
        List<StateFundBreakupResponse> results = new ArrayList<>();
        for (StateFundBreakupUpdateItem item : updates) {
            results.add(applyExpenditureChange(item));
        }
        return results;
    }

    // State Coord flow: each field supplied is the exact new absolute value (not a delta) - the
    // change vs. the current running total is computed per field and can be negative. Applies
    // every entry in the bulk update in one transaction (all-or-nothing).
    @Transactional
    public List<StateFundBreakupResponse> updateFundBreakupsAbsolute(List<StateFundBreakupUpdateItem> updates) {
        if (updates == null || updates.isEmpty()) {
            throw new GrantException("updates is required and must contain at least one entry");
        }
        List<StateFundBreakupResponse> results = new ArrayList<>();
        for (StateFundBreakupUpdateItem item : updates) {
            results.add(applyAbsoluteUpdate(item));
        }
        return results;
    }

    // State Nodal Officer flow for a single state: each *_expenditure param is the exact new
    // absolute total (not a delta) - the frontend computes the running total itself and posts
    // it here, mirroring applyAbsoluteUpdate. The change vs. the current running total is
    // computed and stored, and must not be negative (only State Coord's /edit endpoint can move
    // a value down). Additionally lets an optional proof document be attached per sub-division
    // (HR / IEC-CB / Admin), stored inline in the DB. Used by POST /state-fund-breakup/record.
    @Transactional
    public StateFundBreakupResponse recordExpenditureWithProof(Integer stateId,
                                                                 BigDecimal hrExpenditure, MultipartFile hrProof,
                                                                 BigDecimal iecCbExpenditure, MultipartFile iecCbProof,
                                                                 BigDecimal adminExpenditure, MultipartFile adminProof)
            throws IOException {
        if (stateId == null) {
            throw new GrantException("state_id is required");
        }
        States state = statesRepository.findById(stateId)
                .orElseThrow(() -> new GrantException("state_id " + stateId + " does not exist"));

        // Fail fast on any bad proof file before touching the DB.
        ProofDocument hrDoc = readProofDocument(hrProof);
        ProofDocument iecCbDoc = readProofDocument(iecCbProof);
        ProofDocument adminDoc = readProofDocument(adminProof);

        StateFundBreakup entity = baseFromPrevious(state);

        if (hrExpenditure != null) {
            BigDecimal newValue = nonNegative(hrExpenditure, "hr_expenditure");
            BigDecimal change = nonNegativeChange(newValue.subtract(entity.getHrExpenditure()), "hr_expenditure");
            entity.setHrExpenditureChange(change);
            entity.setHrExpenditure(newValue);
        }
        if (iecCbExpenditure != null) {
            BigDecimal newValue = nonNegative(iecCbExpenditure, "iec_cb_expenditure");
            BigDecimal change = nonNegativeChange(newValue.subtract(entity.getIecCbExpenditure()), "iec_cb_expenditure");
            entity.setIecCbExpenditureChange(change);
            entity.setIecCbExpenditure(newValue);
        }
        if (adminExpenditure != null) {
            BigDecimal newValue = nonNegative(adminExpenditure, "admin_expenditure");
            BigDecimal change = nonNegativeChange(newValue.subtract(entity.getAdminExpenditure()), "admin_expenditure");
            entity.setAdminExpenditureChange(change);
            entity.setAdminExpenditure(newValue);
        }

        if (hrDoc != null) {
            entity.setHrProofDocumentName(hrDoc.name());
            entity.setHrProofDocumentContentType(hrDoc.contentType());
            entity.setHrProofDocumentData(hrDoc.data());
        }
        if (iecCbDoc != null) {
            entity.setIecCbProofDocumentName(iecCbDoc.name());
            entity.setIecCbProofDocumentContentType(iecCbDoc.contentType());
            entity.setIecCbProofDocumentData(iecCbDoc.data());
        }
        if (adminDoc != null) {
            entity.setAdminProofDocumentName(adminDoc.name());
            entity.setAdminProofDocumentContentType(adminDoc.contentType());
            entity.setAdminProofDocumentData(adminDoc.data());
        }

        recalculate(entity);
        entity = fundBreakupRepo.save(entity);
        return toResponse(state, entity);
    }

    public StateFundBreakup getHrProofDocument(Integer id) {
        StateFundBreakup entity = findOrThrow(id);
        if (entity.getHrProofDocumentData() == null) {
            throw new GrantException("No HR proof document has been uploaded for state fund breakup row " + id);
        }
        return entity;
    }

    public StateFundBreakup getIecCbProofDocument(Integer id) {
        StateFundBreakup entity = findOrThrow(id);
        if (entity.getIecCbProofDocumentData() == null) {
            throw new GrantException("No IEC-CB proof document has been uploaded for state fund breakup row " + id);
        }
        return entity;
    }

    public StateFundBreakup getAdminProofDocument(Integer id) {
        StateFundBreakup entity = findOrThrow(id);
        if (entity.getAdminProofDocumentData() == null) {
            throw new GrantException("No Admin proof document has been uploaded for state fund breakup row " + id);
        }
        return entity;
    }

    private StateFundBreakup findOrThrow(Integer id) {
        if (id == null) {
            throw new GrantException("id is required");
        }
        return fundBreakupRepo.findById(id)
                .orElseThrow(() -> new GrantException("state_fund_breakup row not found for id " + id));
    }

    private record ProofDocument(String name, String contentType, byte[] data) {
    }

    private ProofDocument readProofDocument(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            return null;
        }
        String name = file.getOriginalFilename();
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
        return new ProofDocument(name, file.getContentType(), file.getBytes());
    }

    private StateFundBreakup baseFromPrevious(States state) {
        StateFundBreakup previous = fundBreakupRepo
                .findFirstByStateIdOrderByCreatedAtDescIdDesc(state.getId())
                .orElse(null);

        return StateFundBreakup.builder()
                .stateId(state.getId())
                .hrReleased(previous != null ? previous.getHrReleased() : BigDecimal.ZERO)
                .hrReleasedChange(BigDecimal.ZERO)
                .hrExpenditure(previous != null ? previous.getHrExpenditure() : BigDecimal.ZERO)
                .hrExpenditureChange(BigDecimal.ZERO)
                .iecCbReleased(previous != null ? previous.getIecCbReleased() : BigDecimal.ZERO)
                .iecCbReleasedChange(BigDecimal.ZERO)
                .iecCbExpenditure(previous != null ? previous.getIecCbExpenditure() : BigDecimal.ZERO)
                .iecCbExpenditureChange(BigDecimal.ZERO)
                .adminReleased(previous != null ? previous.getAdminReleased() : BigDecimal.ZERO)
                .adminReleasedChange(BigDecimal.ZERO)
                .adminExpenditure(previous != null ? previous.getAdminExpenditure() : BigDecimal.ZERO)
                .adminExpenditureChange(BigDecimal.ZERO)
                .build();
    }

    private StateFundBreakupResponse applyExpenditureChange(StateFundBreakupUpdateItem item) {
        if (item.getStateId() == null) {
            throw new GrantException("state_id is required for every update entry");
        }
        if (item.getHrReleased() != null || item.getIecCbReleased() != null || item.getAdminReleased() != null) {
            throw new GrantException(
                    "This endpoint only accepts *Expenditure changes; released fields are edited via "
                            + "POST /state-fund-breakup/edit");
        }
        States state = statesRepository.findById(item.getStateId())
                .orElseThrow(() -> new GrantException("state_id " + item.getStateId() + " does not exist"));

        // Carry forward the latest row's values (if any) as the base for the new row - every
        // update inserts a brand new row rather than mutating the previous one, so fields
        // untouched this round must be copied across unchanged (change = 0 for them).
        StateFundBreakup entity = baseFromPrevious(state);

        if (item.getHrExpenditure() != null) {
            BigDecimal change = nonNegativeChange(item.getHrExpenditure(), "hr_expenditure");
            entity.setHrExpenditureChange(change);
            entity.setHrExpenditure(entity.getHrExpenditure().add(change));
        }
        if (item.getIecCbExpenditure() != null) {
            BigDecimal change = nonNegativeChange(item.getIecCbExpenditure(), "iec_cb_expenditure");
            entity.setIecCbExpenditureChange(change);
            entity.setIecCbExpenditure(entity.getIecCbExpenditure().add(change));
        }
        if (item.getAdminExpenditure() != null) {
            BigDecimal change = nonNegativeChange(item.getAdminExpenditure(), "admin_expenditure");
            entity.setAdminExpenditureChange(change);
            entity.setAdminExpenditure(entity.getAdminExpenditure().add(change));
        }

        recalculate(entity);
        entity = fundBreakupRepo.save(entity);
        return toResponse(state, entity);
    }

    private StateFundBreakupResponse applyAbsoluteUpdate(StateFundBreakupUpdateItem item) {
        if (item.getStateId() == null) {
            throw new GrantException("state_id is required for every update entry");
        }
        States state = statesRepository.findById(item.getStateId())
                .orElseThrow(() -> new GrantException("state_id " + item.getStateId() + " does not exist"));

        StateFundBreakup entity = baseFromPrevious(state);

        if (item.getHrReleased() != null) {
            BigDecimal newValue = nonNegative(item.getHrReleased(), "hr_released");
            entity.setHrReleasedChange(newValue.subtract(entity.getHrReleased()));
            entity.setHrReleased(newValue);
        }
        if (item.getHrExpenditure() != null) {
            BigDecimal newValue = nonNegative(item.getHrExpenditure(), "hr_expenditure");
            entity.setHrExpenditureChange(newValue.subtract(entity.getHrExpenditure()));
            entity.setHrExpenditure(newValue);
        }
        if (item.getIecCbReleased() != null) {
            BigDecimal newValue = nonNegative(item.getIecCbReleased(), "iec_cb_released");
            entity.setIecCbReleasedChange(newValue.subtract(entity.getIecCbReleased()));
            entity.setIecCbReleased(newValue);
        }
        if (item.getIecCbExpenditure() != null) {
            BigDecimal newValue = nonNegative(item.getIecCbExpenditure(), "iec_cb_expenditure");
            entity.setIecCbExpenditureChange(newValue.subtract(entity.getIecCbExpenditure()));
            entity.setIecCbExpenditure(newValue);
        }
        if (item.getAdminReleased() != null) {
            BigDecimal newValue = nonNegative(item.getAdminReleased(), "admin_released");
            entity.setAdminReleasedChange(newValue.subtract(entity.getAdminReleased()));
            entity.setAdminReleased(newValue);
        }
        if (item.getAdminExpenditure() != null) {
            BigDecimal newValue = nonNegative(item.getAdminExpenditure(), "admin_expenditure");
            entity.setAdminExpenditureChange(newValue.subtract(entity.getAdminExpenditure()));
            entity.setAdminExpenditure(newValue);
        }

        recalculate(entity);
        entity = fundBreakupRepo.save(entity);
        return toResponse(state, entity);
    }

    // Recomputes all 6 derived fields from the 6 editable ones: each sub-domain's balance is
    // released - expenditure, and the three totals are the sum of the respective sub-domain
    // field across HR / IEC-CB / Admin.
    private void recalculate(StateFundBreakup e) {
        e.setHrBalance(e.getHrReleased().subtract(e.getHrExpenditure()));
        e.setIecCbBalance(e.getIecCbReleased().subtract(e.getIecCbExpenditure()));
        e.setAdminBalance(e.getAdminReleased().subtract(e.getAdminExpenditure()));

        BigDecimal totalReleased = e.getHrReleased().add(e.getIecCbReleased()).add(e.getAdminReleased());
        BigDecimal totalExpenditure = e.getHrExpenditure().add(e.getIecCbExpenditure()).add(e.getAdminExpenditure());
        e.setTotalReleased(totalReleased);
        e.setTotalExpenditure(totalExpenditure);
        e.setTotalBalance(totalReleased.subtract(totalExpenditure));
    }

    private BigDecimal nonNegative(BigDecimal value, String field) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new GrantException(field + " must not be negative");
        }
        return value;
    }

    // Used for the Nodal Officer's change/delta fields, which may only ever add to (or leave
    // unchanged, via 0) the running total - a decrease must go through the State Coord's /edit
    // endpoint instead.
    private BigDecimal nonNegativeChange(BigDecimal value, String field) {
        if (value.compareTo(BigDecimal.ZERO) < 0) {
            throw new GrantException(field + " (change) must not be negative");
        }
        return value;
    }

    // stateIds null/empty, or containing the 0 "all states" sentinel, resolves to every state;
    // otherwise every requested id must exist.
    private List<States> resolveStates(List<Integer> stateIds) {
        List<States> states;
        if (stateIds == null || stateIds.isEmpty() || stateIds.contains(0)) {
            states = statesRepository.findAll();
        } else {
            List<States> found = statesRepository.findAllById(stateIds);
            Set<Integer> requested = new HashSet<>(stateIds);
            if (found.size() != requested.size()) {
                Set<Integer> foundIds = found.stream().map(States::getId).collect(Collectors.toSet());
                List<Integer> missing = requested.stream().filter(id -> !foundIds.contains(id)).toList();
                throw new GrantException("state_id(s) do not exist: " + missing);
            }
            states = found;
        }
        return states.stream()
                .sorted(Comparator.comparing(States::getName, Comparator.nullsLast(String::compareTo)))
                .toList();
    }

    private StateFundBreakupResponse toResponse(States state, StateFundBreakup f) {
        if (f == null) {
            return StateFundBreakupResponse.builder()
                    .stateId(state.getId())
                    .stateName(state.getName())
                    .totalReleased(BigDecimal.ZERO)
                    .totalExpenditure(BigDecimal.ZERO)
                    .totalBalance(BigDecimal.ZERO)
                    .hrReleased(BigDecimal.ZERO)
                    .hrReleasedChange(BigDecimal.ZERO)
                    .hrExpenditure(BigDecimal.ZERO)
                    .hrExpenditureChange(BigDecimal.ZERO)
                    .hrBalance(BigDecimal.ZERO)
                    .iecCbReleased(BigDecimal.ZERO)
                    .iecCbReleasedChange(BigDecimal.ZERO)
                    .iecCbExpenditure(BigDecimal.ZERO)
                    .iecCbExpenditureChange(BigDecimal.ZERO)
                    .iecCbBalance(BigDecimal.ZERO)
                    .adminReleased(BigDecimal.ZERO)
                    .adminReleasedChange(BigDecimal.ZERO)
                    .adminExpenditure(BigDecimal.ZERO)
                    .adminExpenditureChange(BigDecimal.ZERO)
                    .adminBalance(BigDecimal.ZERO)
                    .updatedAt(null)
                    .build();
        }
        return StateFundBreakupResponse.builder()
                .id(f.getId())
                .stateId(state.getId())
                .stateName(state.getName())
                .totalReleased(f.getTotalReleased())
                .totalExpenditure(f.getTotalExpenditure())
                .totalBalance(f.getTotalBalance())
                .hrReleased(f.getHrReleased())
                .hrReleasedChange(f.getHrReleasedChange())
                .hrExpenditure(f.getHrExpenditure())
                .hrExpenditureChange(f.getHrExpenditureChange())
                .hrBalance(f.getHrBalance())
                .hrProofDocumentName(f.getHrProofDocumentName())
                .hasHrProofDocument(f.getHrProofDocumentData() != null)
                .hrProofDocumentUrl(f.getHrProofDocumentData() != null
                        ? contextPath + "/state-fund-breakup/" + f.getId() + "/hr-proof-document" : null)
                .iecCbReleased(f.getIecCbReleased())
                .iecCbReleasedChange(f.getIecCbReleasedChange())
                .iecCbExpenditure(f.getIecCbExpenditure())
                .iecCbExpenditureChange(f.getIecCbExpenditureChange())
                .iecCbBalance(f.getIecCbBalance())
                .iecCbProofDocumentName(f.getIecCbProofDocumentName())
                .hasIecCbProofDocument(f.getIecCbProofDocumentData() != null)
                .iecCbProofDocumentUrl(f.getIecCbProofDocumentData() != null
                        ? contextPath + "/state-fund-breakup/" + f.getId() + "/iec-cb-proof-document" : null)
                .adminReleased(f.getAdminReleased())
                .adminReleasedChange(f.getAdminReleasedChange())
                .adminExpenditure(f.getAdminExpenditure())
                .adminExpenditureChange(f.getAdminExpenditureChange())
                .adminBalance(f.getAdminBalance())
                .adminProofDocumentName(f.getAdminProofDocumentName())
                .hasAdminProofDocument(f.getAdminProofDocumentData() != null)
                .adminProofDocumentUrl(f.getAdminProofDocumentData() != null
                        ? contextPath + "/state-fund-breakup/" + f.getId() + "/admin-proof-document" : null)
                .updatedAt(f.getUpdatedAt())
                .build();
    }
}
