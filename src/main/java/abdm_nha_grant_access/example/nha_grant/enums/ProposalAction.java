package abdm_nha_grant_access.example.nha_grant.enums;

import abdm_nha_grant_access.example.nha_grant.Exception.GrantException;

public enum ProposalAction {
    ACCEPT(ProposalStatus.PENDING_AT_NHA_STATE_COORD, ProposalStatus.ACCEPTED_BY_NHA_STATE_COORD, false, false),
    RAISE_QUERY(ProposalStatus.PENDING_AT_NHA_STATE_COORD, ProposalStatus.PENDING_AT_STATE, true, false),
    // Files the proposal away once the coord has accepted it, recording the external file
    // reference (e.g. physical/e-file number) rather than remarks.
    MOVE_TO_FILE(ProposalStatus.ACCEPTED_BY_NHA_STATE_COORD, ProposalStatus.MOVED_TO_FILE, false, true);

    private final ProposalStatus requiredStatus;
    private final ProposalStatus resultingStatus;
    private final boolean remarksRequired;
    private final boolean fileIdRequired;

    ProposalAction(ProposalStatus requiredStatus, ProposalStatus resultingStatus, boolean remarksRequired,
                   boolean fileIdRequired) {
        this.requiredStatus = requiredStatus;
        this.resultingStatus = resultingStatus;
        this.remarksRequired = remarksRequired;
        this.fileIdRequired = fileIdRequired;
    }

    public ProposalStatus getRequiredStatus() {
        return requiredStatus;
    }

    public ProposalStatus getResultingStatus() {
        return resultingStatus;
    }

    public boolean isRemarksRequired() {
        return remarksRequired;
    }

    public boolean isFileIdRequired() {
        return fileIdRequired;
    }

    public static ProposalAction fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new GrantException("action is required and must be one of ACCEPT, RAISE_QUERY, MOVE_TO_FILE");
        }
        try {
            return ProposalAction.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new GrantException("action must be one of ACCEPT, RAISE_QUERY, MOVE_TO_FILE");
        }
    }
}
