-- One-time migration: seeds state_fund_breakup with each state's latest fund_breakup_report
-- row, so the new live-editing feature (StateFundBreakupController) starts with real figures
-- instead of empty/zero rows. Run once, after create_state_fund_breakup_table.sql.
-- state_fund_breakup is append-only (state_id is not unique - see create_state_fund_breakup_
-- table.sql), so this is a plain insert: each state gets one starting history row. Re-running
-- this after users start making live edits through POST /state-fund-breakup will insert another
-- row per state on top of their edits (since the API always reads the latest by created_at,
-- their edits would effectively be reverted) - don't re-run once real edits exist.

INSERT INTO state_fund_breakup (
    state_id,
    hr_released, hr_expenditure, hr_balance,
    iec_cb_released, iec_cb_expenditure, iec_cb_balance,
    admin_released, admin_expenditure, admin_balance,
    total_released, total_expenditure, total_balance
)
SELECT DISTINCT ON (state_id)
    state_id,
    hr_fund_released, hr_expenditure, hr_balance,
    iec_cb_fund_released, iec_cb_expenditure, iec_cb_balance,
    admin_fund_released, admin_expenditure, admin_balance,
    total_fund_released, total_expenditure, total_balance
FROM fund_breakup_report
ORDER BY state_id, report_date DESC, updated_at DESC;
