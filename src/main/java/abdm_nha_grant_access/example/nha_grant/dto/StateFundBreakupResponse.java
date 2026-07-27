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
public class StateFundBreakupResponse {
    private Integer stateId;
    private String stateName;

    private BigDecimal totalReleased;
    private BigDecimal totalExpenditure;
    private BigDecimal totalBalance;

    private BigDecimal hrReleased;
    private BigDecimal hrReleasedChange;
    private BigDecimal hrExpenditure;
    private BigDecimal hrExpenditureChange;
    private BigDecimal hrBalance;

    private BigDecimal iecCbReleased;
    private BigDecimal iecCbReleasedChange;
    private BigDecimal iecCbExpenditure;
    private BigDecimal iecCbExpenditureChange;
    private BigDecimal iecCbBalance;

    private BigDecimal adminReleased;
    private BigDecimal adminReleasedChange;
    private BigDecimal adminExpenditure;
    private BigDecimal adminExpenditureChange;
    private BigDecimal adminBalance;

    private LocalDateTime updatedAt;
}
