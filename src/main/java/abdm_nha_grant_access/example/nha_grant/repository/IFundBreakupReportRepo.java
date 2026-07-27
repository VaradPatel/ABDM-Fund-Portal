package abdm_nha_grant_access.example.nha_grant.repository;

import abdm_nha_grant_access.example.nha_grant.entity.FundBreakupReport;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.Optional;

public interface IFundBreakupReportRepo extends JpaRepository<FundBreakupReport, Integer> {
    Optional<FundBreakupReport> findByReportDateAndStateId(LocalDate reportDate, Integer stateId);
}
