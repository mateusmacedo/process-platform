package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ORDER;
import static dev.processplatform.board.core.application.service.PurchasesBoard.REQUEST;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static dev.processplatform.board.core.application.service.PurchasesBoard.occurrence;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardFact.CardCreated;
import dev.processplatform.board.core.domain.model.CardFact.RunStartRequested;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.DomainFact;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.RunTrigger;

class CreateCardStartTest {

  private static final CardId CONTRACT = new CardId("card-1");
  private static final BoardBindingVersion REVIEW = BindingSamples.version(ID,
      BindingSamples.REVIEW, 3, BindingSamples.terms(DOING,
          new MilestoneColumn("Aprovado", DONE)));

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final Deque<CardId> ids = new ArrayDeque<>(List.of(CONTRACT));
  private final CreateCard createCard = new CreateCard(purchases.grants,
      purchases.boards, purchases.columns, purchases.cards,
      new RunStarts(purchases.bindings, PurchasesBoard::nextRun),
      ids::removeFirst, CLOCK);

  @BeforeEach
  void allowTheUpdate() {
    purchases.grants.allow(WORKSPACE, BoardPermission.UPDATE);
  }

  private CardView create(ColumnId column) {
    return await(createCard.execute(new CreateCard.Command(WORKSPACE, ID,
        column, "Contrato", null, REQUEST)));
  }

  private List<DomainFact> facts() {
    return purchases.log.facts();
  }

  @Test
  void reservesTheRunWhenAPersonCreatesTheCardInTheTriggerColumn() {
    purchases.bindings.put(WORKSPACE, REVIEW);

    CardView created = create(DOING);

    assertEquals(new RunId("run-1"), created.card().run().orElseThrow().run());
    assertEquals(RunTrigger.COLUMN, created.card().run().get().trigger());
    assertEquals(new Revision(1), created.card().revision());
    assertEquals(created.card(), purchases.cards.get(WORKSPACE, CONTRACT));
    assertTrue(facts().get(0) instanceof CardCreated);
    assertEquals(new RunStartRequested(occurrence("card-1"), "run-1",
        "card-1", "b-compras", "contract-review", 3, "proc-contratos", 5,
        List.of("Aprovado"), "column", null), facts().get(1));
  }

  @Test
  void createsWithoutStartInAColumnWithoutBinding() {
    purchases.bindings.put(WORKSPACE, REVIEW);

    CardView created = create(TODO);

    assertEquals(Optional.empty(), created.card().run());
    assertEquals(1, facts().size());
  }

  @Test
  void createsWithoutStartInTheDoneColumn() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DOING));
    purchases.bindings.put(WORKSPACE, REVIEW);

    CardView created = create(DOING);

    assertEquals(Optional.empty(), created.card().run());
    assertEquals(1, facts().size());
  }

  @Test
  void createsWithoutStartWhenTheBindingIsForACardTypeOfTheCatalog() {
    purchases.bindings.put(WORKSPACE, BindingSamples.version(ID,
        BindingSamples.REVIEW, 1, BindingSamples.terms(
            new BindingTrigger.ByColumn(DOING, CardTypeMatch.of(ORDER)))));

    CardView created = create(DOING);

    assertEquals(Optional.empty(), created.card().run());
  }
}
