package abdm_nha_grant_access.example.nha_grant.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "expenditures")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Expenditure {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "state_id", nullable = false)
    private Integer stateId;

    // Stores ProposalCategory.getId() - see abdm_nha_grant_access.example.nha_grant.enums.ProposalCategory
    @Column(name = "category_id", nullable = false)
    private Integer categoryId;

    // Running cumulative expenditure for this state+category as of this row - i.e. the previous
    // row's amountExpenditure (0 if none) plus changeAmount below.
    @Column(name = "amount_expenditure", nullable = false)
    private BigDecimal amountExpenditure;

    // The delta this row applied to reach amountExpenditure above. Positive for a State Nodal
    // Officer's addition (POST /expenditure); can be positive or negative for a State Coord's
    // correction to an exact total (POST /expenditure/set-total).
    @Column(name = "change_amount", nullable = false)
    private BigDecimal changeAmount;

    // Proof document is optional and stored inline as bytes rather than on disk.
    @Column(name = "proof_document_name")
    private String proofDocumentName;

    @Column(name = "proof_document_content_type")
    private String proofDocumentContentType;

    @Column(name = "proof_document_data", columnDefinition = "bytea")
    private byte[] proofDocumentData;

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
