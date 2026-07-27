package abdm_nha_grant_access.example.nha_grant.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

// One state's worth of edits within a bulk update. Every value field is optional and only
// touches what's provided - e.g. a State Nodal Officer's UI would only ever send the
// *Expenditure fields, while a State Coord / State Coord Finance UI can also send the
// *Released fields. Whatever is provided here is combined with the state's existing record and
// the 12 fields (balances + totals) are recalculated server-side.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StateFundBreakupUpdateItem {

    @NotNull(message = "state_id is mandatory")
    private Integer stateId;

    private BigDecimal hrReleased;
    private BigDecimal hrExpenditure;

    private BigDecimal iecCbReleased;
    private BigDecimal iecCbExpenditure;

    private BigDecimal adminReleased;
    private BigDecimal adminExpenditure;
}
