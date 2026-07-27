package abdm_nha_grant_access.example.nha_grant.repository;

import abdm_nha_grant_access.example.nha_grant.entity.Expenditure;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface IExpenditureRepo extends JpaRepository<Expenditure, Integer> {

    // Ordered state-wise (by state name) descending, then most recent first within a state.
    @Query(value = "SELECT e.* FROM expenditures e JOIN states s ON e.state_id = s.id WHERE " +
            "(:stateId IS NULL OR e.state_id = :stateId) AND " +
            "(:categoryId IS NULL OR e.category_id = :categoryId) " +
            "ORDER BY s.name DESC, e.created_at DESC", nativeQuery = true)
    List<Expenditure> search(@Param("stateId") Integer stateId, @Param("categoryId") Integer categoryId);

    // The most recent row for a state+category - its amountExpenditure is the current running
    // cumulative total that a new change/correction is applied on top of.
    Optional<Expenditure> findFirstByStateIdAndCategoryIdOrderByCreatedAtDescIdDesc(Integer stateId,
                                                                                     Integer categoryId);
}
