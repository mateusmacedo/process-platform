package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.graph.domain.model.NodeKind;

class SuggestionPartsReviewTest {

  @Test
  void buildsTheProposalFromTheParts() {
    ProposalVerdict verdict = editingTheBranch().reviewParts(List.of(
        Parts.understanding("Entendi").numbered(1),
        Parts.comparison("valor", "5000").numbered(2),
        Parts.explanation("Vai à diretoria").numbered(3)));

    Proposal proposal = accepted(verdict);
    assertEquals("5000", proposal.operations().getFirst().value());
    assertEquals("Vai à diretoria", proposal.explanation().text());
  }

  @Test
  void keepsOnlyTheRevisionOfARevisedPart() {
    ProposalVerdict verdict = editingTheBranch().reviewParts(List.of(
        Parts.comparison("total", "5000").numbered(1),
        Parts.revision(Parts.comparison("valor", "7000").operation(), 1,
            "dado errado").numbered(2)));

    Proposal proposal = accepted(verdict);
    assertEquals(List.of("7000"), proposal.operations().stream()
        .map(ProposedOperation::value).toList());
  }

  @ParameterizedTest
  @CsvSource({"total, alto, unknown_data", "valor, normal, out_of_selection",
      "valor, outro, unknown_reference"})
  void refusesTheSetWithItsReason(String dataKey, String branchId,
      String reason) {
    ProposalVerdict verdict = editingTheBranch().reviewParts(List.of(Parts
        .operation(Parts.branchComparison(branchId, dataKey, "5000"))
        .numbered(1)));

    assertEquals(reason, verdict.refusal().value());
  }

  @Test
  void refusesTheSetWhoseAwaitedBranchNeverCame() {
    Suggestion describing = requested(SuggestionIntent.DESCRIBE_PROCESS,
        SuggestionSelection.nothing());

    ProposalVerdict verdict = describing.reviewParts(List.of(Parts
        .operation(Parts.insertStep("n1", NodeKind.DECISION, "Urgente?",
            Purchase.REQUEST + "-out", "b1"))
        .numbered(1)));

    assertEquals("unknown_reference", verdict.refusal().value());
  }

  private static Proposal accepted(ProposalVerdict verdict) {
    assertNull(verdict.refusal());
    assertNotNull(verdict.proposal());
    return verdict.proposal();
  }

  private static Suggestion editingTheBranch() {
    return requested(SuggestionIntent.EDIT_BRANCH,
        new SuggestionSelection(Purchase.DECISION, Purchase.HIGH, ""));
  }

  private static Suggestion requested(SuggestionIntent intent,
      SuggestionSelection selection) {
    WorkspaceId workspace = new WorkspaceId("w-1");
    PersonId person = new PersonId("p-1");
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, person,
            new IdempotencyKey("chave-do-pedido-1")),
        workspace, person, "hash-1");
    SuggestionRequest request = new SuggestionRequest(
        intent, "Acima de 5000", List.of(),
        new SuggestionBase("processo-1", 1, 0, List.of()), selection);
    Duration minute = Duration.ofMinutes(1);
    return Suggestion.requested(origin, request, Purchase.graph(),
        new RequestLimits(4_000, 100_000, minute, minute),
        Instant.parse("2026-01-01T00:00:00Z"));
  }
}
