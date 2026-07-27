package abdm_nha_grant_access.example.nha_grant.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class StateFundBreakupBulkUpdateRequest {

    @NotEmpty(message = "updates is mandatory and must contain at least one entry")
    private List<@Valid StateFundBreakupUpdateItem> updates;
}
