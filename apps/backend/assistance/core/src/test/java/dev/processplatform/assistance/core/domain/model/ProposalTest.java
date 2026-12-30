package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ProposalTest {

  @Test
  void isTheSameAfterBeingWrittenAndRead() {
    Proposal proposal = Proposal.ofValues(new ProposalJson()
        .operation("addField", "id", "f1", "nodeId", "n1", "label", "Tipo",
            "fieldType", "choice", "key", "tipo", "required", true,
            "options", List.of("Serviço", "Produto"))
        .operation("connect", "nodeId", "n1", "port", "out", "targetId", "n2")
        .question("Quem aprova?", "n1")
        .example("n1", "tipo", "Produto", "b1", true)
        .reference("field", "n1", "f1").fieldSuggestion("f1", "Produto")
        .build());

    assertEquals(proposal, Proposal.ofValues(proposal.toValues()));
    assertEquals("f1", proposal.explanation().fieldSuggestion().fieldId());
  }

  @Test
  void keepsWhatTheReviewAddedAfterBeingWrittenAndRead() {
    Map<String, Object> before = Map.of("nodeId", "n1");
    Map<String, Object> after = Map.of("nodeId", "n1", "label", "Etapa");
    Proposal reviewed = Proposal
        .ofValues(new ProposalJson().explained("Contorna a diretoria"))
        .reviewed(List.of("a1"),
            List.of(new StepChange("n1", before, after)));

    Proposal read = Proposal.ofValues(reviewed.toValues());

    assertEquals(reviewed, read);
    assertEquals(List.of("a1"), read.bypassedApprovals());
    assertEquals(after, read.changedSteps().getFirst().after());
  }

  @Test
  void writesNothingOfAReviewThatFoundNothing() {
    Proposal proposal = Proposal
        .ofValues(new ProposalJson().explained("Só explica"));

    assertEquals(Set.of("operations", "openQuestions", "examples",
        "explanation"), proposal.toValues().keySet());
  }

  @Test
  void refusesValuesThatAreNotAProposal() {
    Map<String, Object> nothing = Map.of();

    assertThrows(RefusedProposal.class, () -> Proposal.ofValues(nothing));
  }

  @Test
  void stillSaysItIsPartialAfterBeingWrittenAndRead() {
    Proposal partial = Proposal
        .ofValues(new ProposalJson().explained("Parou no meio"))
        .asPartial();

    assertTrue(partial.partial());
    assertEquals(partial, Proposal.ofValues(partial.toValues()));
  }
}
