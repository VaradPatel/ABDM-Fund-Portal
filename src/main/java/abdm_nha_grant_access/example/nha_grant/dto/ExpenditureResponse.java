package abdm_nha_grant_access.example.nha_grant.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExpenditureResponse {
    private Integer id;
    private Integer stateId;
    private String stateName;
    private Integer categoryId;
    private String categoryLabel;
    private BigDecimal amountExpenditure;
    private BigDecimal changeAmount;
    private String proofDocumentName;
    private boolean hasProofDocument;
    private String proofDocumentUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
