package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.CLOCK;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.NOW;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.CardSubject;
import dev.processplatform.board.core.domain.model.AutomationAction.ColumnTarget;
import dev.processplatform.board.core.domain.model.AutomationAction.LabelSource;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;
import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionOutcome;
import dev.processplatform.board.core.domain.model.AutomationExecution.ActionResult;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.Label;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;

/** As ações de uma automação, uma a uma, pelo caminho do gatilho. */
class AutomationActionsTest {

  /** Os motivos de {@link AutomationActions}, que são privados ao caso de uso. */
  private static final String NO_CARD = "O evento não tem o cartão da ação.";
  private static final String NO_PARENT = "O cartão não tem pai.";
  private static final String NO_DONE_COLUMN = "O quadro não tem coluna de conclusão.";
  private static final String ARCHIVED = "O cartão está arquivado: nada a mover.";
  private static final CardId EVENT = new CardId("card-e");
  private static final CardId PARENT = new CardId("card-p");
  private static final AutomationId AUTOMATION = new AutomationId("auto-1");
  private static final PersonId BRUNO = new PersonId("p-bruno");
  private static final LabelId URGENT = new LabelId("l-urgente");

  private final PurchasesBoard purchases = new PurchasesBoard();
  private final InMemoryAutomations automations = new InMemoryAutomations(
      purchases.log);
  private final InMemoryAutomationExecutions executions = new InMemoryAutomationExecutions();
  private final RunAutomations run = new RunAutomations(
      new AutomationBoardPorts(purchases.boards, purchases.columns,
          purchases.cardTypes, purchases.bindings),
      purchases.cards,
      new AutomationRulePorts(automations, new FakeExpressionEngine(),
          purchases.validator),
      executions, CLOCK, NoWorkspaceDeleted.check());
  private int events;

  @Test
  void movesTheEventCardToTheDoneColumnOfTheBoard() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.EVENT_CARD, new ColumnTarget.Done()), Optional.of(EVENT));

    assertEquals(ActionOutcome.APPLIED, result.outcome());
    assertEquals(DONE, eventCard().column());
  }

  @Test
  void aMoveOfAnArchivedEventCardIsIgnored() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));
    place(archived(card(EVENT, TODO, "Caixas")));
    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.EVENT_CARD, new ColumnTarget.Done()), Optional.of(EVENT));
    assertEquals(ActionOutcome.IGNORED, result.outcome());
    assertEquals(ARCHIVED, result.reason().orElseThrow());
    assertEquals(TODO, eventCard().column());
  }

  @Test
  void aParentSubjectIsIgnoredWhenTheParentIsArchived() {
    purchases.boards.put(PurchasesBoard.storedWithDoneColumn(DONE));
    place(linked(EVENT, TODO, "Filho", Optional.of(PARENT)));
    place(archived(card(PARENT, TODO, "Pai")));
    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.PARENT_OF_EVENT_CARD, new ColumnTarget.Done()),
        Optional.of(EVENT));
    assertEquals(ActionOutcome.IGNORED, result.outcome());
    assertEquals(ARCHIVED, result.reason().orElseThrow());
  }

  @Test
  void aMoveToTheDoneColumnIsIgnoredWhenTheBoardHasNone() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.EVENT_CARD, new ColumnTarget.Done()), Optional.of(EVENT));

    assertEquals(ActionOutcome.IGNORED, result.outcome());
    assertEquals(NO_DONE_COLUMN,
        result.reason().orElseThrow());
  }

  @Test
  void aMoveToTheColumnTheEventCardIsAlreadyInIsIgnored() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.EVENT_CARD, new ColumnTarget.EventCardColumn()),
        Optional.of(EVENT));

    assertEquals(ActionOutcome.IGNORED, result.outcome());
    assertEquals("O cartão já está assim.", result.reason().orElseThrow());
  }

  @Test
  void aParentSubjectMovesTheParentOfTheEventCard() {
    place(card(PARENT, TODO, "Mudança"));
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.PARENT_OF_EVENT_CARD, new ColumnTarget.Fixed(DOING)),
        Optional.of(EVENT));

    assertEquals(ActionOutcome.APPLIED, result.outcome());
    assertEquals(DOING,
        await(purchases.cards.find(WORKSPACE, PARENT)).column());
  }

  @Test
  void aParentSubjectIsIgnoredWhenTheEventCardHasNoParent() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.PARENT_OF_EVENT_CARD, new ColumnTarget.Fixed(DOING)),
        Optional.of(EVENT));

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  @Test
  void aParentSubjectIsIgnoredWhenTheParentIsNotStored() {
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.PARENT_OF_EVENT_CARD, new ColumnTarget.Fixed(DOING)),
        Optional.of(EVENT));

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  @Test
  void anActionWithoutTheEventCardIsIgnored() {
    ActionResult result = outcome(new AutomationAction.MoveCard(
        CardSubject.EVENT_CARD, new ColumnTarget.Fixed(DOING)),
        Optional.empty());

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  @Test
  void assignsTheParentAssigneeToTheEventCard() {
    place(assigned(PARENT, TODO, "Mudança", BRUNO));
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD, new PersonSource.ParentAssignee()),
        Optional.of(EVENT));

    assertEquals(ActionOutcome.APPLIED, result.outcome());
    assertEquals(Optional.of(BRUNO), eventCard().assignee());
  }

  @Test
  void anAssignmentIsIgnoredWhenTheParentHasNoAssignee() {
    place(card(PARENT, TODO, "Mudança"));
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD, new PersonSource.ParentAssignee()),
        Optional.of(EVENT));

    assertEquals(NO_PARENT, result.reason().orElseThrow());
  }

  @Test
  void anAssignmentFromTheParentIsIgnoredWhenThereIsNoParent() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD, new PersonSource.ParentAssignee()),
        Optional.of(EVENT));

    assertEquals(NO_PARENT, result.reason().orElseThrow());
  }

  @Test
  void anAssignmentFromAMissingParentIsIgnored() {
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD, new PersonSource.ParentAssignee()),
        Optional.of(EVENT));

    assertEquals(NO_PARENT, result.reason().orElseThrow());
  }

  @Test
  void anAssignmentToTheSameResponsibleIsIgnored() {
    place(assigned(EVENT, TODO, "Caixas", BRUNO));

    ActionResult result = outcome(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD, new PersonSource.Fixed(BRUNO)),
        Optional.of(EVENT));

    assertEquals(ActionOutcome.IGNORED, result.outcome());
  }

  @Test
  void anAssignmentWithoutTheEventCardIsIgnored() {
    ActionResult result = outcome(new AutomationAction.AssignCard(
        CardSubject.EVENT_CARD, new PersonSource.Fixed(BRUNO)),
        Optional.empty());

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  @Test
  void aLabelThatTheBoardDoesNotHaveFailsWithItsReason() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.AddLabel(
        CardSubject.EVENT_CARD, new LabelSource.Fixed(URGENT)),
        Optional.of(EVENT));

    assertEquals(ActionOutcome.FAILED, result.outcome());
    assertTrue(result.reason().isPresent());
  }

  @Test
  void theParentLabelsAreIgnoredWhenThereIsNoParent() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.AddLabel(
        CardSubject.EVENT_CARD, new LabelSource.ParentLabels()),
        Optional.of(EVENT));

    assertEquals(NO_PARENT, result.reason().orElseThrow());
  }

  @Test
  void theParentLabelsAreIgnoredWhenTheParentHasNone() {
    place(card(PARENT, TODO, "Mudança"));
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.AddLabel(
        CardSubject.EVENT_CARD, new LabelSource.ParentLabels()),
        Optional.of(EVENT));

    assertEquals(NO_PARENT, result.reason().orElseThrow());
  }

  @Test
  void aLabelWithoutTheEventCardIsIgnored() {
    ActionResult result = outcome(new AutomationAction.AddLabel(
        CardSubject.EVENT_CARD, new LabelSource.Fixed(URGENT)),
        Optional.empty());

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  @Test
  void setsANumberFieldOfTheCardType() {
    purchases.cardTypes.put(WORKSPACE, PurchasesBoard.orderType(0));
    place(typed(EVENT, TODO, "Pedido"));

    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.EVENT_CARD, "amount", "10"), Optional.of(EVENT));

    assertEquals(ActionOutcome.APPLIED, result.outcome());
  }

  @Test
  void aValueThatTheFieldTypeDoesNotServeFails() {
    purchases.cardTypes.put(WORKSPACE, PurchasesBoard.orderType(0));
    place(typed(EVENT, TODO, "Pedido"));

    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.EVENT_CARD, "amount", "dez"), Optional.of(EVENT));

    assertEquals(ActionOutcome.FAILED, result.outcome());
    assertTrue(result.reason().isPresent());
  }

  @Test
  void aFieldTheCardTypeDoesNotHaveFails() {
    purchases.cardTypes.put(WORKSPACE, PurchasesBoard.orderType(0));
    place(typed(EVENT, TODO, "Pedido"));

    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.EVENT_CARD, "inexistente", "x"), Optional.of(EVENT));

    assertEquals(ActionOutcome.FAILED, result.outcome());
  }

  @Test
  void aFieldOnACardWithoutTypeFails() {
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.EVENT_CARD, "amount", "10"), Optional.of(EVENT));

    assertEquals(ActionOutcome.FAILED, result.outcome());
  }

  @Test
  void aFieldWithoutTheEventCardIsIgnored() {
    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.EVENT_CARD, "amount", "10"), Optional.empty());

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  @Test
  void aFieldOnAMissingParentIsIgnored() {
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.PARENT_OF_EVENT_CARD, "amount", "10"), Optional.of(EVENT));

    assertEquals(NO_CARD, result.reason().orElseThrow());
  }

  private ActionResult outcome(AutomationAction action, Optional<CardId> card) {
    automations.put(WORKSPACE, automation(action));
    events++;
    List<AutomationExecution> recorded = await(run.execute(
        new RunAutomations.Command(WORKSPACE, Optional.of(ID),
            new RunAutomations.Trigger("e-" + events, "card.moved", 1,
                "corr-1", 0, Optional.empty(), card))));
    return recorded.get(0).actions().get(0);
  }

  private Automation automation(AutomationAction action) {
    return new Automation(AUTOMATION, ID, WORKSPACE, AutomationScope.BOARD,
        new Automation.Definition("Reação", true,
            new AutomationTrigger.Event("card.moved", 1), Optional.empty(),
            List.of(action)),
        NOW, "p-ana", NOW, "p-ana", Revision.unsaved());
  }

  private Card eventCard() {
    return await(purchases.cards.find(WORKSPACE, EVENT));
  }

  /** Grava o cartão e soma-o à coluna, como os casos de uso fazem. */
  private void place(Card card) {
    purchases.cards.put(WORKSPACE, card);
    Column column = purchases.columns.get(WORKSPACE, card.column());
    purchases.columns.put(WORKSPACE, new Column(column.id(), column.board(),
        column.name(), column.position(), column.wip(), column.hidden(),
        column.locked(), column.occupancy() + 1,
        Optional.of(card.position()), column.revision()));
  }

  private static Card card(CardId id,
      dev.processplatform.board.core.domain.model.ColumnId column,
      String title) {
    return PurchasesBoard.card(id, column, 1, Position.first(), title);
  }

  /** O mesmo cartão, arquivado pela própria raiz. */
  private static Card archived(Card card) {
    return new Card(card.id(), card.board(), card.column(), card.number(),
        card.position(), card.title(), card.description(), card.type(),
        card.fields(), card.labels(), card.due(), card.checklist(),
        card.assignee(), card.parent(), card.blockers(), card.relations(),
        card.children(), card.attachments(),
        Optional.of(new Archival(CLOCK.instant(), card.id())), card.revision(),
        card.run(), card.delegation());
  }

  private static Card linked(CardId id,
      dev.processplatform.board.core.domain.model.ColumnId column, String title,
      Optional<CardId> parent) {
    return PurchasesBoard.linked(id, column, 2, title, parent, List.of(),
        ChildCounts.none());
  }

  /** Um cartão do tipo "Pedido", com os campos do tipo. */
  private static Card typed(CardId id,
      dev.processplatform.board.core.domain.model.ColumnId column,
      String title) {
    return new Card(id, ID, column, 3, Position.first(), title, "",
        Optional.of(PurchasesBoard.ORDER),
        new CardFieldValues(Map.of("invoice", "NF-1")), List.of(),
        Optional.empty(), Checklist.none(), Optional.empty(), Optional.empty(),
        0, Revision.unsaved());
  }

  /** Um cartão com responsável, que o construtor público recebe. */
  private static Card assigned(CardId id,
      dev.processplatform.board.core.domain.model.ColumnId column, String title,
      PersonId person) {
    return new Card(id, ID, column, 1, Position.first(), title, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.of(person), Optional.empty(), 0,
        Revision.unsaved());
  }

  @Test
  void aLabelOfTheBoardIsAddedToTheEventCard() {
    purchases.boards.put(boardWithLabel());
    place(card(EVENT, TODO, "Caixas"));

    ActionResult result = outcome(new AutomationAction.AddLabel(
        CardSubject.EVENT_CARD, new LabelSource.Fixed(URGENT)),
        Optional.of(EVENT));

    assertEquals(ActionOutcome.APPLIED, result.outcome());
    assertEquals(List.of(URGENT), eventCard().labels());
  }

  @Test
  void aSetFieldOnACardWhoseTypeIsNotStoredFails() {
    place(typed(EVENT, TODO, "Pedido"));

    ActionResult result = outcome(new AutomationAction.SetField(
        CardSubject.EVENT_CARD, "amount", "10"), Optional.of(EVENT));

    assertEquals(ActionOutcome.FAILED, result.outcome());
  }

  @Test
  void theParentLabelsAreIgnoredWhenTheParentIsNotStored() {
    place(linked(EVENT, TODO, "Caixas", Optional.of(PARENT)));

    ActionResult result = outcome(new AutomationAction.AddLabel(
        CardSubject.EVENT_CARD, new LabelSource.ParentLabels()),
        Optional.of(EVENT));

    assertEquals(NO_PARENT, result.reason().orElseThrow());
  }

  /** O quadro de compras com o rótulo "Urgente" no catálogo. */
  private static Board boardWithLabel() {
    return new Board(ID, WORKSPACE, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(),
        new BoardLabels(List.of(new Label(URGENT, "Urgente", Color.INFO))),
        1, 0, Revision.unsaved());
  }
}
