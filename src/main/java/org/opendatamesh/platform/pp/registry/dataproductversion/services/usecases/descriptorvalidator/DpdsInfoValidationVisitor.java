package org.opendatamesh.platform.pp.registry.dataproductversion.services.usecases.descriptorvalidator;

import org.opendatamesh.dpds.model.info.ContactPoint;
import org.opendatamesh.dpds.model.info.Owner;
import org.opendatamesh.dpds.model.info.Team;
import org.opendatamesh.dpds.model.info.TeamMember;
import org.opendatamesh.dpds.visitors.info.InfoVisitor;

import java.time.LocalDate;
import java.util.List;

class DpdsInfoValidationVisitor implements InfoVisitor {

    private static final String TEAM_FIELD_PATH = "info.team";

    private final DpdsDescriptorValidationContext context;
    private String currentTeamMemberFieldPath;

    DpdsInfoValidationVisitor(DpdsDescriptorValidationContext context) {
        this.context = context;
    }

    @Override
    public void visit(Owner owner) {
        if (owner == null) {
            context.addError("info.owner", "Owner section is null");
            return;
        }
        DpdsValidationHelpers.validateRequiredStringField(owner.getId(), "info.owner.id", context);
    }

    @Override
    public void visit(Team team) {
        // Team is optional (DPDS 1.1.0): only its members have required fields
        if (team == null || team.getMembers() == null) return;

        List<TeamMember> members = team.getMembers();
        for (int i = 0; i < members.size(); i++) {
            TeamMember member = members.get(i);
            currentTeamMemberFieldPath = TEAM_FIELD_PATH + ".members[" + i + "]";
            if (member == null) {
                context.addError(currentTeamMemberFieldPath, "Team member is null");
            } else {
                member.accept(this);
            }
        }
        currentTeamMemberFieldPath = null;
    }

    @Override
    public void visit(TeamMember teamMember) {
        if (teamMember == null) return;
        String fieldPath = currentTeamMemberFieldPath != null ? currentTeamMemberFieldPath : TEAM_FIELD_PATH + ".members[]";

        DpdsValidationHelpers.validateRequiredStringField(teamMember.getUsername(), fieldPath + ".username", context);

        LocalDate dateIn = DpdsValidationHelpers.validateIsoDateIfPresent(teamMember.getDateIn(), fieldPath + ".dateIn", context);
        LocalDate dateOut = DpdsValidationHelpers.validateIsoDateIfPresent(teamMember.getDateOut(), fieldPath + ".dateOut", context);
        // dateOut is the first day out of the team: on or before dateIn the member was never part of it
        if (dateIn != null && dateOut != null && !dateOut.isAfter(dateIn)) {
            context.addError(fieldPath + ".dateOut",
                    String.format("dateOut '%s' must be after dateIn '%s'", teamMember.getDateOut(), teamMember.getDateIn()));
        }
    }

    @Override
    public void visit(ContactPoint contactPoint) {
        // ContactPoint is optional, no required fields
    }
}
