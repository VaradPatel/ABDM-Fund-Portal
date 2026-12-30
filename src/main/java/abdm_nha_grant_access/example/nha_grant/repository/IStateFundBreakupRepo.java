package abdm_nha_grant_access.example.nha_grant.repository;

import abdm_nha_grant_access.example.nha_grant.entity.StateFundBreakup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface IStateFundBreakupRepo extends JpaRepository<StateFundBreakup, Integer> {

    // state_id is not unique (append-only history) - the latest row for the state is the one
    // with the highest created_at, ties broken by id (the higher-id row was inserted later).
    Optional<StateFundBreakup> findFirstByStateIdOrderByCreatedAtDescIdDesc(Integer stateId);

    @Query(value = "SELECT DISTINCT ON (state_id) * FROM state_fund_breakup " +
            "WHERE state_id IN (:stateIds) ORDER BY state_id, created_at DESC, id DESC",
            nativeQuery = true)
    List<StateFundBreakup> findLatestByStateIdIn(@Param("stateIds") List<Integer> stateIds);

    // One row per state per calendar day - the latest update on that day, for states/days
    // within the given range (used by the day-by-day /fund-breakup/summary view).
    @Query(value = "SELECT DISTINCT ON (state_id, created_at::date) * FROM state_fund_breakup " +
            "WHERE state_id IN (:stateIds) AND created_at::date BETWEEN :startDate AND :endDate " +
            "ORDER BY state_id, created_at::date, created_at DESC, id DESC",
            nativeQuery = true)
    List<StateFundBreakup> findLatestPerDayByStateIdInAndDateBetween(@Param("stateIds") List<Integer> stateIds,
                                                                      @Param("startDate") LocalDate startDate,
                                                                      @Param("endDate") LocalDate endDate);

    // Distinct calendar days (most recent first) that have at least one update for the given
    // states - used to find the 2 most recent days for /fund-breakup/latest-two-days.
    // Returns java.sql.Date rather than LocalDate directly: Spring Data can't reliably convert
    // a single-column native query result straight to List<LocalDate> (throws a ConversionFailed
    // error), so the caller converts each element with Date::toLocalDate instead.
    @Query(value = "SELECT DISTINCT created_at::date AS d FROM state_fund_breakup " +
            "WHERE state_id IN (:stateIds) ORDER BY d DESC",
            nativeQuery = true)
    List<Date> findDistinctDatesByStateIdInOrderByDateDesc(@Param("stateIds") List<Integer> stateIds);

    // One row per state per calendar day - the latest update on that day, restricted to a
    // specific set of days (used to fetch the 2 latest days once they're known).
    @Query(value = "SELECT DISTINCT ON (state_id, created_at::date) * FROM state_fund_breakup " +
            "WHERE state_id IN (:stateIds) AND created_at::date IN (:dates) " +
            "ORDER BY state_id, created_at::date, created_at DESC, id DESC",
            nativeQuery = true)
    List<StateFundBreakup> findLatestPerDayByStateIdInAndDateIn(@Param("stateIds") List<Integer> stateIds,
                                                                 @Param("dates") List<LocalDate> dates);

    // One row per state per calendar day, restricted to that state's own 2 most recent calendar
    // days with an update - independently per state, unlike findDistinctDatesByStateIdInOrderByDateDesc
    // + findLatestPerDayByStateIdInAndDateIn, which force every requested state onto the same
    // shared pair of dates (so a state last updated on a different day comes back with no row,
    // i.e. null, for those dates). Used by /fund-breakup/latest-two-days when sumStates=false.
    @Query(value = "SELECT DISTINCT ON (sfb.state_id, sfb.created_at::date) sfb.* " +
            "FROM state_fund_breakup sfb " +
            "WHERE sfb.state_id IN (:stateIds) " +
            "AND sfb.created_at::date >= (" +
            "    SELECT MIN(d) FROM (" +
            "        SELECT DISTINCT created_at::date AS d FROM state_fund_breakup sfb2 " +
            "        WHERE sfb2.state_id = sfb.state_id ORDER BY d DESC LIMIT 2" +
            "    ) recent_dates" +
            ") " +
            "ORDER BY sfb.state_id, sfb.created_at::date, sfb.created_at DESC, sfb.id DESC",
            nativeQuery = true)
    List<StateFundBreakup> findLatestTwoDaysPerStateIn(@Param("stateIds") List<Integer> stateIds);
}
