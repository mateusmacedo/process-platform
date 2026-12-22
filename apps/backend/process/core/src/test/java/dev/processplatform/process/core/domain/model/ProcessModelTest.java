package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.port.out.Receipt;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Semantics;

class ProcessModelTest {

  private static final WorkspaceId WS = new WorkspaceId("w-1");

  @Test
  void findsAPermissionByItsCode() {
    assertEquals(Optional.of(ProcessPermission.PUBLISH),
        ProcessPermission.of("processes:publish"));
    assertEquals(Optional.empty(), ProcessPermission.of("boards:read"));
  }

  @Test
  void requiresTheGrantedPermissions() {
    WorkspaceGrants grants = new WorkspaceGrants(WS, new PersonId("p-ana"),
        Set.of(ProcessPermission.READ));

    grants.require(ProcessPermission.READ);

    assertTrue(grants.allows(ProcessPermission.READ));
    assertFalse(grants.allows(ProcessPermission.CREATE));
    assertEquals(ProcessError.Code.FORBIDDEN, assertThrows(
        ProcessError.class, () -> grants.require(ProcessPermission.CREATE))
        .code());
  }

  @Test
  void acceptsOnlyVisibleCharactersInTheIdempotencyKey() {
    assertEquals("k-1", new IdempotencyKey("k-1").value());
    for (String key : new String[]{"", "com espaço", "a".repeat(129)}) {
      assertEquals(ProcessError.Code.INVALID_INPUT, assertThrows(
          ProcessError.class, () -> new IdempotencyKey(key)).code());
    }
  }

  @Test
  void answersTheSameRequestOfAReceipt() {
    Receipt receipt = new Receipt("hash-1", "result");

    assertTrue(receipt.answers("hash-1"));
    assertFalse(receipt.answers("hash-2"));
    assertEquals("result", receipt.result(String.class));
  }

  @Test
  void copiesThePageItems() {
    List<String> items = new java.util.ArrayList<>(List.of("a"));

    Page<String> page = new Page<>(items, "next");
    items.add("b");

    assertEquals(List.of("a"), page.items());
  }

  @Test
  void refusesAVersionBelowTheFirst() {
    GraphHash hash = GraphHash.of(Graph.empty());
    DraftRevisionId revision = new DraftRevisionId("r");
    PersonId author = new PersonId("p");

    assertThrows(IllegalArgumentException.class,
        () -> new VersionSummary(0, hash, revision, author, Instant.EPOCH,
            VersionState.ACTIVE, Semantics.CURRENT));
  }

  @Test
  void comparesTheNameWithoutCaseOrOuterSpaces() {
    ProcessDefinition definition = new ProcessDefinition(new ProcessId("p-1"),
        WS, "  Admissão ", null, false, 0, 0, Revision.unsaved());

    assertEquals("admissão", definition.nameKey());
  }

  @Test
  void idsAreNeverBlank() {
    assertThrows(IllegalArgumentException.class, () -> new ProcessId(" "));
    assertThrows(IllegalArgumentException.class,
        () -> new WorkspaceId(""));
    assertThrows(IllegalArgumentException.class, () -> new PersonId(" "));
    assertThrows(IllegalArgumentException.class,
        () -> new DraftRevisionId(""));
    assertEquals("p", new ProcessId("p").value());
  }

  @Test
  void eachEnumOfTheModelNamesItsValueAsTheDocumentWrites() {
    assertEquals("warning", Severity.WARNING.value());
    assertEquals("changed", RevisionChange.CHANGED.value());
    assertEquals("deactivated", VersionState.DEACTIVATED.value());
  }
}
