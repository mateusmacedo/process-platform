package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/** A entrada da condição: chaves sempre presentes, neutros e paridade. */
class AutomationEntryTest {

  private static final Instant AT = Instant.parse("2026-12-17T12:00:00Z");

  @Test
  void aCardlessEventKeepsEveryKeyWithItsNeutralValue() {
    ExpressionEngine.Scope scope = new AutomationEntry(
        new AutomationEntry.EntryEvent("card.moved", 1, Optional.empty(),
            Optional.empty()),
        AutomationEntry.EntryCard.NONE).scope();

    assertEquals(Map.of("tipo", "card.moved", "versao", 1.0, "instante", "",
        "causa", ""), scope.input().get("evento"));
    assertEquals(Map.of("id", "", "titulo", "", "coluna", "", "responsavel",
        "", "prazo", "", "etiquetas", List.of(), "campos", Map.of(), "pai", "",
        "irmaos", Map.of("total", 0.0, "concluidos", 0.0)),
        scope.input().get("cartao"));
  }

  @Test
  void carriesTheInstantOfAScheduleAndTheCauseOfARunClose() {
    ExpressionEngine.Scope scope = new AutomationEntry(
        new AutomationEntry.EntryEvent("schedule", 1, Optional.of(AT),
            Optional.of("completed")),
        AutomationEntry.EntryCard.NONE).scope();

    assertEquals(Map.of("tipo", "schedule", "versao", 1.0, "instante",
        AT.toString(), "causa", "completed"), scope.input().get("evento"));
  }

  @Test
  void countsTheSiblingsAsTheParentGivesThem() {
    Map<?, ?> cardData = (Map<?, ?>) new AutomationEntry(eventMoved(),
        AutomationEntry.EntryCard.of(card(), "card-p", 3, 1)).scope().input()
        .get("cartao");

    assertEquals(Map.of("total", 3.0, "concluidos", 1.0),
        cardData.get("irmaos"));
  }

  @Test
  void readsTheCardAsPlainValues() {
    assertEquals(new AutomationEntry.EntryCard("card-c", "Caixas", "col-todo",
        "p-ana", "2026-12-20", List.of("l-urgente"),
        Map.of("peso", "2.5", "urgente", "true", "nota", "NF-1"), "card-p", 3,
        1), AutomationEntry.EntryCard.of(card(), "card-p", 3, 1));
  }

  @Test
  void theSampleAndTheRunGiveTheSameScope() {
    AutomationSample sample = new AutomationSample("card.moved", 1,
        new AutomationSample.Card("card-c", "col-todo", "p-ana", "card-p",
            "2026-12-20", List.of("l-urgente"),
            Map.of("peso", "2.5", "urgente", "true", "nota", "NF-1"), 3, 1,
            "Caixas"));
    ExpressionEngine.Scope run = new AutomationEntry(eventMoved(),
        AutomationEntry.EntryCard.of(card(), "card-p", 3, 1)).scope();

    assertEquals(run, sample.scope());
  }

  @Test
  void theCauseOfARunCloseReachesTheSampleAndTheRunAlike() {
    AutomationSample sample = new AutomationSample("run.closed", 1,
        new AutomationSample.Card("card-c", "col-todo", "", "", "",
            List.of(), Map.of()),
        Optional.of("completed"));
    ExpressionEngine.Scope run = new AutomationEntry(
        new AutomationEntry.EntryEvent("run.closed", 1, Optional.empty(),
            Optional.of("completed")),
        new AutomationEntry.EntryCard("card-c", "", "col-todo", "", "",
            List.of(), Map.of(), "", 0, 0))
        .scope();

    assertEquals(run, sample.scope());
  }

  @Test
  void aSampleWithoutTitleOrSiblingsHasTheNeutrals() {
    ExpressionEngine.Scope scope = new AutomationSample("card.moved", 1,
        new AutomationSample.Card("card-c", "col-todo", "", "", "", List.of(),
            Map.of()))
        .scope();

    assertEquals("", ((Map<?, ?>) scope.input().get("cartao")).get("titulo"));
    assertEquals(Map.of("total", 0.0, "concluidos", 0.0),
        ((Map<?, ?>) scope.input().get("cartao")).get("irmaos"));
  }

  @Test
  void theSampleAndTheExecutionGiveTheSameScopeForTheSameCardAndEvent() {
    AutomationEntry.EntryEvent event = new AutomationEntry.EntryEvent(
        "run.closed", 1, Optional.empty(), Optional.of("completed"));
    ExpressionEngine.Scope execution = new AutomationEntry(event,
        AutomationEntry.EntryCard.of(card(), "card-p", 3, 2)).scope();
    ExpressionEngine.Scope sample = new AutomationSample("run.closed", 1,
        new AutomationSample.Card("card-c", "col-todo", "p-ana", "card-p",
            "2026-12-20", List.of("l-urgente"),
            Map.of("peso", "2.5", "urgente", "true", "nota", "NF-1"), 3, 2,
            "Caixas"),
        Optional.of("completed"), Optional.empty()).scope();
    assertEquals(execution, sample);
  }

  private static AutomationEntry.EntryEvent eventMoved() {
    return new AutomationEntry.EntryEvent("card.moved", 1, Optional.empty(),
        Optional.empty());
  }

  /** Um cartão com tipo, campos de três tipos, etiqueta, prazo e responsável. */
  private static Card card() {
    return new Card(new CardId("card-c"), new BoardId("board-1"),
        new ColumnId("col-todo"), 7, Position.first(), "Caixas", "",
        Optional.of(new CardTypeId("type-pedido")),
        new CardFieldValues(Map.of("peso", new BigDecimal("2.50"), "urgente",
            true, "nota", "NF-1")),
        List.of(new LabelId("l-urgente")),
        Optional.of(new CardDue(LocalDate.of(2026, 12, 20), false)),
        Checklist.none(), Optional.of(new PersonId("p-ana")),
        Optional.of(new CardId("card-p")), 0, Revision.unsaved());
  }
}
