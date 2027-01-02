package dev.processplatform.access.adapters.out.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.agent.profiles.domain.model.AgentAction;
import dev.processplatform.access.core.domain.model.ModelProvider;
import dev.processplatform.access.core.domain.model.AgentStatus;
import dev.processplatform.access.core.domain.model.AgentScope;
import dev.processplatform.access.core.domain.model.AgentProfileChoice;
import dev.processplatform.access.core.domain.model.AgentOperators;
import dev.processplatform.access.core.domain.model.AgentId;
import dev.processplatform.access.core.domain.model.Agent;
import dev.processplatform.access.core.application.service.ChangeMemberAttributes;
import dev.processplatform.access.core.application.service.WorkspaceAccess;
import dev.processplatform.access.core.application.service.WorkspaceMember;
import dev.processplatform.access.core.domain.model.DirectoryGroup;
import dev.processplatform.access.core.domain.model.GroupId;
import dev.processplatform.access.core.domain.model.GroupKind;
import dev.processplatform.access.core.domain.model.MemberAttributes;
import dev.processplatform.access.core.domain.model.Membership;
import dev.processplatform.access.core.domain.model.MembershipStatus;
import dev.processplatform.access.core.domain.model.Permission;
import dev.processplatform.access.core.domain.model.Person;
import dev.processplatform.access.core.domain.model.PersonId;
import dev.processplatform.access.core.domain.model.Profile;
import dev.processplatform.access.core.domain.model.Role;
import dev.processplatform.access.core.domain.model.RoleId;
import dev.processplatform.access.core.domain.model.Workspace;
import dev.processplatform.access.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.NewReceipt;
import dev.processplatform.idempotency.ReceiptScope;
import dev.processplatform.outbox.IdempotencyRecord;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: a ida e volta passa pelo documento que a tabela grava, porque lista,
 * mapa vazio e booleano mudam de forma na conversão.
 */
class ReceiptImagesTest {

  private static final PersonId ANA = new PersonId("p-ana");
  private static final Profile PROFILE = new Profile("Ana Souza",
      "ana@example.com");

  // WHY: a resposta leva do agrupamento só o tipo e o id, então o nome volta
  // igual ao id e os membros voltam vazios.
  private static final DirectoryGroup REFERENCE = new DirectoryGroup(
      new GroupId("g-1"), GroupKind.GROUP, "g-1", Set.of(), 0);

  private static Stream<Object> results() {
    return Stream.of(
        new WorkspaceAccess(
            new Workspace(new WorkspaceId("w-1"), "Jurídico"),
            Set.of(Permission.BOARDS_READ, Permission.ROLES_MANAGE)),
        new WorkspaceAccess(
            new Workspace(new WorkspaceId("w-1"), "Jurídico"), Set.of()),
        new Person(ANA, PROFILE, false),
        new Person(ANA, PROFILE, true),
        new Role(new RoleId("r-1"), "Leitura", Set.of(Permission.BOARDS_READ),
            0),
        new DirectoryGroup(new GroupId("g-1"), GroupKind.GROUP, "Fiscal",
            Set.of(ANA), 0),
        new DirectoryGroup(new GroupId("g-1"), GroupKind.GROUP, "Fiscal",
            Set.of(), 0),
        member(MembershipStatus.PENDING,
            Instant.parse("2026-12-30T12:00:00Z"), Map.of("floor", "3"),
            List.of(REFERENCE)),
        member(MembershipStatus.ACTIVE, null, Map.of(), List.of()),
        new ChangeMemberAttributes.Changed(member(MembershipStatus.ACTIVE, null,
            Map.of("floor", "3"), List.of(REFERENCE)), Set.of("floor")));
  }

  @ParameterizedTest
  @MethodSource("results")
  void answersWhatWasKeptAfterTheTripThroughTheTable(Object result) {
    assertEquals(result, afterTheTable(result));
  }

  @Test
  void keepsNoImageForTheCommandWithoutResult() {
    assertEquals("none", ReceiptImages.of(null).format());
    assertNull(afterTheTable(null));
  }

  @Test
  void keepsOfAGroupOfTheMemberOnlyTheKindAndTheId() {
    DirectoryGroup full = new DirectoryGroup(new GroupId("g-1"),
        GroupKind.GROUP, "Fiscal", Set.of(ANA, new PersonId("p-bia")), 7);

    Object kept = afterTheTable(member(MembershipStatus.ACTIVE, null, Map.of(),
        List.of(full)));

    assertEquals(List.of(REFERENCE), ((WorkspaceMember) kept).groups());
  }

  @Test
  void keepsTheRevisionOfAGroup() {
    DirectoryGroup group = new DirectoryGroup(new GroupId("g-1"),
        GroupKind.GROUP, "Fiscal", Set.of(ANA), 7);

    assertEquals(7, ((DirectoryGroup) afterTheTable(group)).version());
  }

  @Test
  void keepsAnAgentWholeWithItsRevision() {
    Agent agent = new Agent(new AgentId("a-1"), "Triador", ANA,
        new AgentProfileChoice("purpose-triage", 1, "Triagem"),
        ModelProvider.OPENAI,
        new AgentScope(List.of("justification"),
            List.of("purpose", "evidence"),
            List.of(AgentAction.CONTRIBUTE, AgentAction.COMPLETE)),
        AgentStatus.ACTIVE, 7);

    assertEquals(agent, afterTheTable(agent));
  }

  @Test
  void refusesTheImageOfAnAgentWithAnUnknownAction() {
    ReceiptImages.Image image = ReceiptImages.of(new Agent(new AgentId("a-1"),
        "Triador", ANA,
        new AgentProfileChoice("purpose-triage", 1, "Triagem"),
        ModelProvider.OPENAI,
        new AgentScope(List.of("justification"), List.of("purpose"),
            List.of(AgentAction.CONTRIBUTE)),
        AgentStatus.ACTIVE, 7));
    Map<String, AttributeValue> fields = new HashMap<>(image.fields());
    fields.put("actions",
        AttributeValue.fromL(List.of(AttributeValue.fromS("fly"))));

    var format = image.format();
    assertThrows(IllegalStateException.class,
        () -> ReceiptImages.result(format, fields));
  }

  @Test
  void keepsTheSwitchOfTheAgentsWithItsRevision() {
    AgentOperators settings = new AgentOperators(true, 3);

    assertEquals(settings, afterTheTable(settings));
  }

  @Test
  void refusesTheImageOfAnUnknownFormat() {
    Map<String, AttributeValue> fields = Map.of();

    assertThrows(IllegalStateException.class,
        () -> ReceiptImages.result("workspace-v2", fields));
  }

  @Test
  void refusesToKeepAResultWithoutAFormat() {
    Object result = new WorkspaceId("w-1");

    assertThrows(IllegalStateException.class, () -> ReceiptImages.of(result));
  }

  private static Object afterTheTable(Object result) {
    NewReceipt receipt = new NewReceipt(
        new ReceiptScope("p-ana", new IdempotencyKey("key-1")), "hash-1",
        result);
    Map<String, AttributeValue> item = ReceiptWrites
        .document(receipt, Instant.now()).toMap();
    return ReceiptImages.result(IdempotencyRecord.outcome(item),
        IdempotencyRecord.result(item));
  }

  private static WorkspaceMember member(MembershipStatus status,
      Instant invitedAt, Map<String, String> attributes,
      List<DirectoryGroup> groups) {
    Membership membership = new Membership(new WorkspaceId("w-1"), ANA,
        Set.of(new RoleId("r-1")), 0, status, invitedAt,
        new MemberAttributes(attributes));
    return new WorkspaceMember(membership, PROFILE, groups);
  }
}
