package dev.processplatform.access.core.application.service;

import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.KEY;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.answered;
import static dev.processplatform.access.core.application.service.KeyedLegalWorkspace.replayed;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ANA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.BIA;
import static dev.processplatform.access.core.application.service.LegalWorkspace.CAIO;
import static dev.processplatform.access.core.application.service.LegalWorkspace.ID;
import static dev.processplatform.access.core.application.service.LegalWorkspace.READER;
import static dev.processplatform.access.core.application.service.LegalWorkspace.actor;
import static dev.processplatform.access.core.application.service.LegalWorkspace.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.PersonId;
import org.junit.jupiter.api.Test;

class MemberCommandReplayTest {

  private static final GroupId TEAM = new GroupId("g-team");

  private final KeyedLegalWorkspace legal = new KeyedLegalWorkspace();

  @Test
  void repeatsTheCreatedGroup() {
    var command = createCommand();
    Replayable<DirectoryGroup> first = answered(
        createGroup().execute(command, KEY));

    Replayable<DirectoryGroup> second = replayed(
        createGroup().execute(command, KEY));

    assertEquals(first.value(), second.value());
    assertEquals(1, await(legal.groups.in(ID)).size());
  }

  @Test
  void theLoserThatFindsTheNameTakenRepeatsTheWinnerAnswer() {
    var command = createCommand();
    Replayable<DirectoryGroup> winner = answered(
        createGroup().execute(command, KEY));
    legal.receipts.missNext();

    Replayable<DirectoryGroup> loser = replayed(
        createGroup().execute(command, KEY));

    assertEquals(winner.value(), loser.value());
  }

  @Test
  void repeatsTheUpdatedGroup() {
    team(ANA);
    UpdateGroup update = new UpdateGroup(legal.resolveGrants,
        legal.memberships, legal.groups, legal.receipts);
    var command = new UpdateGroup.Command(actor(ANA), ID, TEAM, "Cobrança",
        Set.of(ANA, BIA), legal.groupRevision(TEAM));
    Replayable<DirectoryGroup> first = answered(update.execute(command, KEY));

    Replayable<DirectoryGroup> second = replayed(update.execute(command, KEY));

    assertEquals(first.value(), second.value());
  }

  @Test
  void repeatsTheGroupDeletionInsteadOfNotFound() {
    team(ANA);
    DeleteGroup delete = new DeleteGroup(legal.resolveGrants, legal.groups,
        legal.receipts);
    var command = new DeleteGroup.Command(actor(ANA), ID, TEAM,
        legal.groupRevision(TEAM));
    answered(delete.execute(command, KEY));

    var repeated = answered(delete.execute(command, KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheAssignedMember() {
    var command = new AssignMember.Command(actor(BIA), ID, CAIO,
        Set.of(READER), legal.memberRevision(CAIO));
    Replayable<WorkspaceMember> first = answered(
        assignMember().execute(command, KEY));

    Replayable<WorkspaceMember> second = replayed(
        assignMember().execute(command, KEY));

    assertEquals(first.value().membership(), second.value().membership());
  }

  @Test
  void repeatsTheRemovalInsteadOfNotFound() {
    legal.join(CAIO, READER);
    RemoveMember remove = new RemoveMember(legal.resolveGrants,
        legal.memberships, legal.groups, legal.agents, legal.receipts);
    answered(
        remove.execute(actor(BIA), ID, CAIO, legal.memberRevision(CAIO), KEY));

    var repeated = answered(
        remove.execute(actor(BIA), ID, CAIO, legal.memberRevision(CAIO), KEY));
    assertTrue(repeated.replayed(), "the answer comes from the receipt");
  }

  @Test
  void repeatsTheChangedAttributes() {
    var command = new ChangeMemberAttributes.Command(actor(ANA), ID, BIA,
        new MemberAttributes(Map.of("floor", "3")), legal.memberRevision(BIA));
    var first = answered(changeAttributes().execute(command, KEY));

    var second = replayed(changeAttributes().execute(command, KEY));

    assertEquals(first.value().member().membership(),
        second.value().member().membership());
    assertEquals(first.value().keys(), second.value().keys());
  }

  @Test
  void theReceiptOfAnAssignmentLeavesOutTheOtherMembersOfTheGroups() {
    team(ANA, BIA);
    answered(assignMember().execute(
        new AssignMember.Command(actor(ANA), ID, BIA, Set.of(READER),
            legal.memberRevision(BIA)),
        KEY));

    Object kept = keptResult();

    assertKeepsNoOtherMember(
        assertInstanceOf(WorkspaceMember.class, kept).groups());
  }

  @Test
  void theReceiptOfAttributesLeavesOutTheOtherMembersOfTheGroups() {
    team(ANA, BIA);
    answered(changeAttributes().execute(
        new ChangeMemberAttributes.Command(actor(ANA), ID, BIA,
            new MemberAttributes(Map.of("floor", "3")),
            legal.memberRevision(BIA)),
        KEY));

    Object kept = keptResult();

    assertKeepsNoOtherMember(
        assertInstanceOf(ChangeMemberAttributes.Changed.class, kept).member()
            .groups());
  }

  private Object keptResult() {
    assertEquals(1, legal.receipts.written().size(), "one receipt is kept");
    return legal.receipts.written().getFirst().result();
  }

  private static void assertKeepsNoOtherMember(List<DirectoryGroup> groups) {
    assertTrue(groups.stream().anyMatch(group -> group.id().equals(TEAM)),
        "the response refers to the group");
    assertFalse(
        groups.stream().anyMatch(group -> group.members().contains(ANA)),
        "the receipt must not keep the other members");
  }

  private void team(PersonId... m) {
    legal.group(TEAM.value(), GroupKind.GROUP, "Fiscal", m);
  }

  private CreateGroup.Command createCommand() {
    return new CreateGroup.Command(actor(ANA), ID, GroupKind.GROUP,
        "Fiscal", Set.of(ANA));
  }

  private CreateGroup createGroup() {
    return new CreateGroup(legal.resolveGrants, legal.memberships, legal.groups,
        legal.ids(GroupId::new), legal.receipts);
  }

  private AssignMember assignMember() {
    return new AssignMember(legal.resolveGrants, legal.people,
        legal.memberships, legal.groups, legal.receipts);
  }

  private ChangeMemberAttributes changeAttributes() {
    return new ChangeMemberAttributes(legal.resolveGrants, legal.memberships,
        legal.people, legal.groups, legal.receipts);
  }
}
