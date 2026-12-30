package abdm_nha_grant_access.example.nha_grant.security;

import abdm_nha_grant_access.example.nha_grant.entity.Proposal;
import abdm_nha_grant_access.example.nha_grant.entity.User;
import abdm_nha_grant_access.example.nha_grant.repository.IProposalRepo;
import abdm_nha_grant_access.example.nha_grant.repository.UserRepo;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

// Backing bean for @PreAuthorize checks on POST APIs. Role tiers (see roles table):
// 1 = State Nodal Officer (state-scoped - only their own state(s) via user_state_role),
// 2/3/4 = NHA State Coord / Coord-finance / Manager (common access - any state),
// 5 = NHA Admin (full access, no restriction).
@Component("accessGuard")
public class AccessGuard {

    private static final int STATE_NODAL_OFFICER_ROLE_ID = 1;
    private static final int NHA_ADMIN_ROLE_ID = 5;
    private static final List<Integer> NHA_COMMON_ROLE_IDS = List.of(2, 3, 4);

    @Autowired
    private UserRepo userRepo;

    @Autowired
    private IProposalRepo proposalRepo;

    public boolean canAccessState(Integer stateId) {
        if (stateId == null) {
            return false;
        }
        User user = currentUser();
        if (user == null) {
            return false;
        }
        Integer roleId = user.getRoleId();
        if (roleId == null) {
            return false;
        }
        if (roleId == NHA_ADMIN_ROLE_ID || NHA_COMMON_ROLE_IDS.contains(roleId)) {
            return true;
        }
        if (roleId == STATE_NODAL_OFFICER_ROLE_ID) {
            return userRepo.findStateIdByRole(STATE_NODAL_OFFICER_ROLE_ID, user.getId()).contains(stateId);
        }
        return false;
    }

    public boolean canAccessStates(List<Integer> stateIds) {
        return stateIds != null && !stateIds.isEmpty() && stateIds.stream().allMatch(this::canAccessState);
    }

    public boolean canAccessProposal(String requestId) {
        if (requestId == null || requestId.isBlank()) {
            return false;
        }
        Optional<Proposal> proposal = proposalRepo.findByRequestId(requestId.trim());
        return proposal.isPresent() && canAccessState(proposal.get().getStateId());
    }

    public boolean isAdmin() {
        User user = currentUser();
        return user != null && NHA_ADMIN_ROLE_ID == (user.getRoleId() != null ? user.getRoleId() : -1);
    }

    private User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated() || authentication.getName() == null) {
            return null;
        }
        return userRepo.findByEmail(authentication.getName()).orElse(null);
    }
}
