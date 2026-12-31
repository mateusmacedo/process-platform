package dev.processplatform.assistance.core.application.service;

import static dev.processplatform.assistance.core.support.TestAwait.awaitResult;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import dev.processplatform.assistance.core.domain.model.GivenAnswer;
import dev.processplatform.assistance.core.domain.model.Parts;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.SuggestionSelection;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.process.graph.domain.model.NodeKind;

class DeliverPartTest {

  private final AnswerBench bench = new AnswerBench();
  private final Scenario scenario = bench.scenario;

  @Test
  void numbersAndStoresTheAcceptedPartRenewingTheLease() {
    Suggestion attempted = claim(scenario.pending());

    ToolResult result = deliver(attempted,
        Parts.comparison("valor", "5000"));

    assertFalse(result.refused());
    assertEquals(1, ((Number) result.value().get("seq")).intValue());
    assertEquals(
        List.of(Parts.comparison("valor", "5000").numbered(1)),
        bench.progress.stored(attempted.id()));
    assertEquals(List.of(Scenario.NOW.plusSeconds(55)),
        bench.progress.leases());
  }

  /** WHY: a tela monta a regra pelas partes, e não pela proposta final. */
  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {"1.000 | 1000", "R$ 999,99 | 999.99",
      "1,234 | 1.234", "2 mil | 2000"})
  void storesTheAmountAlreadyRead(String written, String read) {
    Suggestion attempted = claim(scenario.pending());

    deliver(attempted, Parts.comparison("valor", written));

    assertEquals(List.of(Parts.comparison("valor", read).numbered(1)),
        bench.progress.stored(attempted.id()));
  }

  @Test
  void continuesTheNumberingOfTheAttemptBefore() {
    Suggestion attempted = claim(scenario.pending());
    bench.progress.seed(attempted.id(),
        Parts.understanding("Entendi").numbered(1));

    deliver(attempted, Parts.comparison("valor", "5000"));

    assertEquals(List.of(1, 2), seqs(attempted));
  }

  @ParameterizedTest
  @CsvSource({"WRONG_TYPE, out_of_contract",
      "OTHER_BRANCH, out_of_selection",
      "NO_BRANCH, unknown_reference", "NO_DATA, unknown_data"})
  void refusesAPartWithItsReasonAndStoresNothing(String what, String code) {
    Suggestion attempted = claim(scenario.pending());

    ToolResult result = deliver(attempted, wrong(what));

    assertTrue(result.refused());
    assertEquals(code, result.refusalCode());
    assertTrue(bench.progress.stored(attempted.id()).isEmpty());
  }

  @ParameterizedTest
  @CsvSource({"R$ 5.000", "cinco mil"})
  void acceptsAnExcerptOfTheTextOrOfTheAnswers(String excerpt) {
    Suggestion attempted = claim(answered());

    ToolResult result = deliver(attempted,
        Parts.quoting(Parts.comparison("valor", "5000"), excerpt));

    assertFalse(result.refused());
    assertEquals(List.of(1), seqs(attempted));
  }

  @Test
  void refusesAnExcerptThePersonNeverWrote() {
    Suggestion attempted = claim(answered());

    ToolResult result = deliver(attempted,
        Parts.quoting(Parts.comparison("valor", "5000"), "dez mil"));

    assertEquals("unknown_source", result.refusalCode());
    assertTrue(bench.progress.stored(attempted.id()).isEmpty());
  }

  @Test
  void seesTheBlocksOfThePartsAlreadyAccepted() {
    Suggestion attempted = claim(describing());
    SuggestionPart field = Parts.operation(
        Parts.addNumberField("f1", "n1", "Prazo", "prazo"));

    ToolResult before = deliver(attempted, field);
    deliver(attempted, Parts.operation(
        Parts.addStep("n1", NodeKind.HUMAN_TASK, "Conferir")));
    ToolResult after = deliver(attempted, field);

    assertEquals("unknown_reference", before.refusalCode());
    assertFalse(after.refused());
    assertEquals(List.of(1, 2), seqs(attempted));
  }

  /** A proposta agrupa as operações por tipo; a parte guardada é a que chegou. */
  @Test
  void storesThePartThatArrivedAndNotTheLastOneOfTheProposal() {
    Suggestion attempted = claim(describing());
    List<SuggestionPart> arrived = List.of(
        Parts.operation(
            Parts.addStep("n1", NodeKind.HUMAN_TASK, "Conferir")),
        Parts.operation(
            Parts.addNumberField("f1", "n1", "Prazo", "prazo")),
        Parts.operation(
            Parts.addStep("n2", NodeKind.HUMAN_TASK, "Comprar")));

    arrived.forEach(part -> deliver(attempted, part));

    assertEquals(
        arrived.stream().map(SuggestionPart::operation).toList(),
        bench.progress.stored(attempted.id()).stream()
            .map(SuggestionPart::operation).toList());
  }

  @Test
  void acceptsANewDecisionThatAlreadyLinksABranchStillToCome() {
    Suggestion attempted = claim(describing());

    ToolResult result = deliver(attempted, Parts.operation(
        Parts.insertStep("n1", NodeKind.DECISION, "Urgente?",
            Purchase.REQUEST + "-out", "b1")));

    assertFalse(result.refused());
    assertEquals(List.of(1), seqs(attempted));
  }

  @Test
  void refusesABranchStillToComeOnABlockThatIsNotADecision() {
    Suggestion attempted = claim(describing());

    ToolResult result = deliver(attempted, Parts.operation(
        Parts.insertStep("n1", NodeKind.HUMAN_TASK, "Conferir",
            Purchase.REQUEST + "-out", "b1")));

    assertEquals("unknown_reference", result.refusalCode());
    assertTrue(bench.progress.stored(attempted.id()).isEmpty());
  }

  @Test
  void refusesAConnectionFromABranchStillToCome() {
    Suggestion attempted = claim(describing());
    deliver(attempted, Parts.operation(
        Parts.addStep("n1", NodeKind.DECISION, "Urgente?")));

    ToolResult result = deliver(attempted,
        Parts.operation(Parts.connect("n1", "b1", Purchase.MERGE)));

    assertEquals("unknown_reference", result.refusalCode());
    assertEquals(List.of(1), seqs(attempted));
  }

  @ParameterizedTest
  @CsvSource(value = {"1|dado errado|false", "7|dado errado|true",
      "1|''|true"}, delimiter = '|')
  void revisesOnlyAnExistingPartAndSaysWhy(int replaces, String reason,
      boolean refused) {
    Suggestion attempted = claim(scenario.pending());
    bench.progress.seed(attempted.id(),
        Parts.comparison("valor", "5000").numbered(1));

    ToolResult result = deliver(attempted, Parts.revision(
        Parts.comparison("valor", "7000").operation(), replaces, reason));

    assertEquals(refused, result.refused());
    assertEquals(refused ? List.of(1) : List.of(1, 2), seqs(attempted));
  }

  @Test
  void refusesWhenTheAttemptNoLongerOwnsTheSuggestion() {
    Suggestion attempted = claim(scenario.pending());
    scenario.store.seed(attempted.attempted(Scenario.NOW.plusSeconds(55)));

    ToolResult result = deliver(attempted,
        Parts.comparison("valor", "5000"));

    assertTrue(result.refused());
    assertTrue(bench.progress.stored(attempted.id()).isEmpty());
  }

  private static SuggestionPart wrong(String what) {
    return switch (what) {
      case "WRONG_TYPE" -> Parts.operation(
          Parts.addStep("n1", NodeKind.HUMAN_TASK, "Conferir"));
      case "OTHER_BRANCH" -> Parts.operation(
          Parts.branchComparison(Purchase.NORMAL, "valor", "5000"));
      case "NO_BRANCH" -> Parts.operation(
          Parts.branchComparison("outro", "valor", "5000"));
      default -> Parts.comparison("total", "5000");
    };
  }

  private ToolResult deliver(Suggestion attempted, SuggestionPart part) {
    DeliverPart useCase = new DeliverPart(bench.progress, bench.limits,
        scenario.clock);
    return awaitResult(
        useCase.execute(new DeliverPart.Command(attempted, part)));
  }

  private Suggestion claim(Suggestion suggestion) {
    Suggestion claimed = suggestion.attempted(Scenario.NOW.plusSeconds(55));
    scenario.store.seed(claimed);
    return claimed;
  }

  private Suggestion answered() {
    return requested(SuggestionIntent.EDIT_BRANCH,
        List.of(new GivenAnswer("Qual o limite?", "cinco mil")),
        new SuggestionSelection(Purchase.DECISION, Purchase.HIGH, ""));
  }

  private Suggestion describing() {
    return requested(SuggestionIntent.DESCRIBE_PROCESS, List.of(),
        SuggestionSelection.nothing());
  }

  private Suggestion requested(SuggestionIntent intent,
      List<GivenAnswer> answers, SuggestionSelection selection) {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(Scenario.WORKSPACE, FakeGrants.ANA, Scenario.KEY),
        Scenario.WORKSPACE, FakeGrants.ANA, "hash-3");
    Suggestion suggestion = Suggestion.requested(origin,
        new SuggestionRequest(intent, "Acima de R$ 5.000", answers,
            Scenario.base(), selection),
        Purchase.graph(), Scenario.LIMITS, scenario.clock.instant());
    scenario.store.seed(suggestion);
    return suggestion;
  }

  private List<Integer> seqs(Suggestion suggestion) {
    return bench.progress.stored(suggestion.id()).stream()
        .map(SuggestionPart::seq).toList();
  }
}
