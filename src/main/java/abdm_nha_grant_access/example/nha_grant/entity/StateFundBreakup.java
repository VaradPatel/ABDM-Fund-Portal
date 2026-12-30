package abdm_nha_grant_access.example.nha_grant.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// Live, directly-editable per-state fund breakup (HR / IEC-CB / Admin). Replaces the old
// workflow of uploading a "Fund Breakups" excel (see FundBreakupReport/FundBreakupReportFile)
// with state coordinators editing values straight through the API - append-only: every update
// inserts a new row for the state rather than overwriting the previous one, so state_id is not
// unique. Reads always resolve to the latest row per state (highest created_at).
@Entity
@Table(name = "state_fund_breakup")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StateFundBreakup {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "state_id", nullable = false)
    private Integer stateId;

    @Column(name = "hr_released", nullable = false)
    private BigDecimal hrReleased;

    // The delta applied to hrReleased to reach the value above (0 if this row didn't touch it).
    // Set by a State Coord via POST /state-fund-breakup/edit, which supplies the absolute new
    // value and lets the service compute the change.
    @Column(name = "hr_released_change", nullable = false)
    private BigDecimal hrReleasedChange;

    @Column(name = "hr_expenditure", nullable = false)
    private BigDecimal hrExpenditure;

    // The delta applied to hrExpenditure to reach the value above (0 if this row didn't touch
    // it). Set either by a State Nodal Officer via POST /state-fund-breakup (who supplies the
    // change directly, must be > 0) or a State Coord via POST /state-fund-breakup/edit (who
    // supplies the absolute new value and lets the service compute the change).
    @Column(name = "hr_expenditure_change", nullable = false)
    private BigDecimal hrExpenditureChange;

    // Derived: hrReleased - hrExpenditure. Recomputed by the service on every save.
    @Column(name = "hr_balance", nullable = false)
    private BigDecimal hrBalance;

    // Optional proof document for this row's HR expenditure entry (POST /state-fund-breakup/record),
    // stored inline as bytes rather than on disk - same convention as Expenditure.proofDocument*.
    @Column(name = "hr_proof_document_name")
    private String hrProofDocumentName;

    @Column(name = "hr_proof_document_content_type")
    private String hrProofDocumentContentType;

    @Column(name = "hr_proof_document_data", columnDefinition = "bytea")
    private byte[] hrProofDocumentData;

    @Column(name = "iec_cb_released", nullable = false)
    private BigDecimal iecCbReleased;

    @Column(name = "iec_cb_released_change", nullable = false)
    private BigDecimal iecCbReleasedChange;

    @Column(name = "iec_cb_expenditure", nullable = false)
    private BigDecimal iecCbExpenditure;

    @Column(name = "iec_cb_expenditure_change", nullable = false)
    private BigDecimal iecCbExpenditureChange;

    // Derived: iecCbReleased - iecCbExpenditure. Recomputed by the service on every save.
    @Column(name = "iec_cb_balance", nullable = false)
    private BigDecimal iecCbBalance;

    // Optional proof document for this row's IEC-CB expenditure entry (POST /state-fund-breakup/record).
    @Column(name = "iec_cb_proof_document_name")
    private String iecCbProofDocumentName;

    @Column(name = "iec_cb_proof_document_content_type")
    private String iecCbProofDocumentContentType;

    @Column(name = "iec_cb_proof_document_data", columnDefinition = "bytea")
    private byte[] iecCbProofDocumentData;

    @Column(name = "admin_released", nullable = false)
    private BigDecimal adminReleased;

    @Column(name = "admin_released_change", nullable = false)
    private BigDecimal adminReleasedChange;

    @Column(name = "admin_expenditure", nullable = false)
    private BigDecimal adminExpenditure;

    @Column(name = "admin_expenditure_change", nullable = false)
    private BigDecimal adminExpenditureChange;

    // Derived: adminReleased - adminExpenditure. Recomputed by the service on every save.
    @Column(name = "admin_balance", nullable = false)
    private BigDecimal adminBalance;

    // Optional proof document for this row's Admin expenditure entry (POST /state-fund-breakup/record).
    @Column(name = "admin_proof_document_name")
    private String adminProofDocumentName;

    @Column(name = "admin_proof_document_content_type")
    private String adminProofDocumentContentType;

    @Column(name = "admin_proof_document_data", columnDefinition = "bytea")
    private byte[] adminProofDocumentData;

    // Derived: sum of the three *Released fields. Recomputed by the service on every save.
    @Column(name = "total_released", nullable = false)
    private BigDecimal totalReleased;

    // Derived: sum of the three *Expenditure fields. Recomputed by the service on every save.
    @Column(name = "total_expenditure", nullable = false)
    private BigDecimal totalExpenditure;

    // Derived: totalReleased - totalExpenditure. Recomputed by the service on every save.
    @Column(name = "total_balance", nullable = false)
    private BigDecimal totalBalance;

    @Column(name = "created_at", columnDefinition = "timestamp default CURRENT_TIMESTAMP")
    private LocalDateTime createdAt;

    @Column(name = "updated_at", columnDefinition = "timestamp default CURRENT_TIMESTAMP")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
