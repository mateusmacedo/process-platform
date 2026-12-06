package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardFact.BoardCreated;
import dev.playground.board.core.domain.model.BoardFact.BoardDeleted;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelAdded;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelRecolored;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelRemoved;
import dev.playground.board.core.domain.model.BoardFact.BoardLabelRenamed;
import dev.playground.board.core.domain.model.BoardFact.BoardRenamed;
import dev.playground.board.core.domain.model.BoardFact.BoardRuleDisabled;
import dev.playground.board.core.domain.model.BoardFact.BoardRuleEnabled;
import dev.playground.board.core.domain.model.BoardFact.CodePrefixChanged;
import dev.playground.board.core.domain.model.BoardFact.DoneColumnChosen;
import dev.playground.board.core.domain.model.BoardFact.DoneColumnCleared;
import dev.playground.board.core.domain.model.CardFact.AttachmentAdded;
import dev.playground.board.core.domain.model.CardFact.AttachmentRemoved;
import dev.playground.board.core.domain.model.CardFact.BlockerAdded;
import dev.playground.board.core.domain.model.CardFact.BlockerRemoved;
import dev.playground.board.core.domain.model.CardFact.CardChecklistChanged;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.playground.board.core.domain.model.CardFact.CardDueChanged;
import dev.playground.board.core.domain.model.CardFact.CardDueCleared;
import dev.playground.board.core.domain.model.CardFact.CardDueCompleted;
import dev.playground.board.core.domain.model.CardFact.CardDueReopened;
import dev.playground.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.playground.board.core.domain.model.CardFact.CardLabelsChanged;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.CardParentChanged;
import dev.playground.board.core.domain.model.CardFact.CardRef;
import dev.playground.board.core.domain.model.CardFact.CardRetitled;
import dev.playground.board.core.domain.model.CardFact.CardTypeChanged;
import dev.playground.board.core.domain.model.CardFact.CardTypeCleared;
import dev.playground.board.core.domain.model.CardFact.ChecklistItemConverted;
import dev.playground.board.core.domain.model.CardFact.LabelRef;
import dev.playground.board.core.domain.model.CardFact.WipLimitExceeded;
import dev.playground.board.core.domain.model.CardTypeFact.CardTypeAdded;
import dev.playground.board.core.domain.model.CardTypeFact.CardTypeFieldsDefined;
import dev.playground.board.core.domain.model.CardTypeFact.CardTypeRecolored;
import dev.playground.board.core.domain.model.CardTypeFact.CardTypeRemoved;
import dev.playground.board.core.domain.model.CardTypeFact.CardTypeRenamed;
import dev.playground.board.core.domain.model.ColumnFact.ColumnAdded;
import dev.playground.board.core.domain.model.ColumnFact.ColumnHidden;
import dev.playground.board.core.domain.model.ColumnFact.ColumnLocked;
import dev.playground.board.core.domain.model.ColumnFact.ColumnRemoved;
import dev.playground.board.core.domain.model.ColumnFact.ColumnRenamed;
import dev.playground.board.core.domain.model.ColumnFact.ColumnRepositioned;
import dev.playground.board.core.domain.model.ColumnFact.ColumnShown;
import dev.playground.board.core.domain.model.ColumnFact.ColumnUnlocked;
import dev.playground.board.core.domain.model.ColumnFact.WipLimitRemoved;
import dev.playground.board.core.domain.model.ColumnFact.WipLimitSet;
import dev.playground.board.core.domain.model.CommentFact.CommentAdded;
import dev.playground.board.core.domain.model.CommentFact.CommentRemoved;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class FactsTest {

  private static final Occurrence AT = new Occurrence("w-1", "x-1", "p-ana",
      "2026-12-05T12:00:00Z");

  @Test
  void namesEveryFactAsAggregateFactAndVersion() {
    List<DomainFact> facts = List.of(new BoardCreated(AT, "Compras", "QD"),
        new BoardRenamed(AT, "Pedidos"), new CodePrefixChanged(AT, "PD"),
        new DoneColumnChosen(AT, "c-done"), new DoneColumnCleared(AT),
        new BoardRuleEnabled(AT, "CHILD_INHERITS"),
        new BoardRuleDisabled(AT, "CHILD_INHERITS"), new BoardDeleted(AT),
        new ColumnAdded(AT, "b-1", "Fazendo", "a0"),
        new ColumnRenamed(AT, "Feito"), new ColumnRepositioned(AT, "a1"),
        new WipLimitSet(AT, 3, true), new WipLimitRemoved(AT),
        new ColumnHidden(AT), new ColumnShown(AT), new ColumnLocked(AT),
        new ColumnUnlocked(AT), new ColumnRemoved(AT),
        new CardCreated(AT, "b-1", "c-todo", 1, "Comprar"),
        new CardRetitled(AT, "Comprar café"), new CardDescriptionChanged(AT),
        new CardMoved(AT, "c-todo", "c-doing", "a1"),
        new WipLimitExceeded(AT, "c-doing", 4, 3),
        new CardTypeChanged(AT, "t-1"), new CardTypeCleared(AT),
        new CardFieldsChanged(AT, List.of("amount")),
        new CardTypeAdded(AT, "b-1", "Pedido", "info", List.of("amount")),
        new CardTypeRenamed(AT, "Compra"), new CardTypeRecolored(AT, "danger"),
        new CardTypeFieldsDefined(AT, List.of("amount")),
        new CardTypeRemoved(AT));

    List<String> types = new ArrayList<>();
    for (DomainFact fact : facts) {
      types.add(fact.type());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("board.created.v1", "board.renamed.v1",
        "board.code-prefix-changed.v1", "board.done-column-chosen.v1",
        "board.done-column-cleared.v1", "board.rule-enabled.v1",
        "board.rule-disabled.v1", "board.deleted.v1", "column.added.v1",
        "column.renamed.v1", "column.repositioned.v1",
        "column.wip-limit-set.v1", "column.wip-limit-removed.v1",
        "column.hidden.v1", "column.shown.v1", "column.locked.v1",
        "column.unlocked.v1", "column.removed.v1", "card.created.v1",
        "card.retitled.v1", "card.description-changed.v1", "card.moved.v1",
        "card.wip-limit-exceeded.v1", "card.type-changed.v1",
        "card.type-cleared.v1", "card.fields-changed.v1", "card-type.added.v1",
        "card-type.renamed.v1", "card-type.recolored.v1",
        "card-type.fields-defined.v1", "card-type.removed.v1"), types);
  }

  @Test
  void namesTheFactsOfLabelsDueChecklistAndComments() {
    LabelRef urgent = new LabelRef("l-1", "Urgente");
    List<DomainFact> facts = List.of(
        new BoardLabelAdded(AT, "l-1", "Urgente", "danger"),
        new BoardLabelRenamed(AT, "l-1", "Prioridade"),
        new BoardLabelRecolored(AT, "l-1", "warning"),
        new BoardLabelRemoved(AT, "l-1"),
        new CardLabelsChanged(AT, List.of(urgent), List.of()),
        new CardDueChanged(AT, "2026-12-10"), new CardDueCleared(AT),
        new CardDueCompleted(AT), new CardDueReopened(AT),
        new CardChecklistChanged(AT, 1, 3), new CommentAdded(AT, "card-1"),
        new CommentRemoved(AT, "card-1"));

    List<String> types = new ArrayList<>();
    for (DomainFact fact : facts) {
      types.add(fact.type());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("board.label-added.v1", "board.label-renamed.v1",
        "board.label-recolored.v1", "board.label-removed.v1",
        "card.labels-changed.v1", "card.due-changed.v1",
        "card.due-cleared.v1", "card.due-completed.v1",
        "card.due-reopened.v1", "card.checklist-changed.v1",
        "comment.added.v1", "comment.removed.v1"), types);
  }

  @Test
  void namesTheFactsOfAttachments() {
    List<DomainFact> facts = List.of(
        new AttachmentAdded(AT, "a-1", "orcamento.pdf"),
        new AttachmentRemoved(AT, "a-1", "orcamento.pdf"));

    List<String> types = new ArrayList<>();
    for (DomainFact fact : facts) {
      types.add(fact.type());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("card.attachment-added.v1",
        "card.attachment-removed.v1"), types);
  }

  @Test
  void writesThePersonOrTheSystemAsTheActor() {
    Actor ana = Actor.of(new PersonId("p-ana"));

    assertEquals("p-ana", ana.value());
    assertFalse(ana.isSystem());
    assertEquals("system", Actor.system().value());
    assertTrue(Actor.system().isSystem());
    assertThrows(NullPointerException.class, () -> new Actor(null));
  }

  @Test
  void stampsTheOccurrenceWithWorkspaceAuthorAndInstant() {
    Authorship by = new Authorship(new WorkspaceId("w-1"), Actor.system(),
        Instant.parse("2026-12-05T12:00:00Z"));

    assertEquals(new Occurrence("w-1", "c-1", "system",
        "2026-12-05T12:00:00Z"), by.occurrence("c-1"));
    assertThrows(NullPointerException.class,
        () -> new Occurrence("w-1", null, "system", "2026"));
  }

  @Test
  void addsTheFactsOfTheNextChange() {
    Change<String> first = Change.of("a", new ColumnHidden(AT));

    Change<String> both = first.andThen(state -> Change
        .of(state + "b", new ColumnShown(AT)));
    Change<String> unchanged = first.andThen(Change::none);

    assertEquals("ab", both.state());
    assertEquals(List.of(new ColumnHidden(AT), new ColumnShown(AT)),
        both.facts());
    assertEquals(first, unchanged);
    assertTrue(Change.none("a").isEmpty());
    assertFalse(first.isEmpty());
  }

  @Test
  void acceptsAnIdempotencyKeyOfVisibleAsciiUpToTheLimit() {
    String longest = "k".repeat(IdempotencyKey.MAX_LENGTH);

    assertEquals(longest, new IdempotencyKey(longest).value());
    assertEquals("a-1_~!", new IdempotencyKey("a-1_~!").value());
  }

  @Test
  void refusesAnInvalidIdempotencyKey() {
    String tooLong = "k".repeat(IdempotencyKey.MAX_LENGTH + 1);

    for (String invalid : new String[]{null, "", tooLong, "com espaço",
        "acentuação", "tab\tkey"}) {
      BoardError error = assertThrows(BoardError.class,
          () -> new IdempotencyKey(invalid));
      assertEquals(Code.INVALID_INPUT, error.code());
    }
  }

  @Test
  void attributesTheRequestToTheAuthor() {
    IdempotencyKey key = new IdempotencyKey("key-1");
    CommandRequest request = new CommandRequest(key, "hash", "corr");
    Actor ana = Actor.of(new PersonId("p-ana"));

    CommandContext context = request.by(ana);

    assertEquals(new CommandContext(ana, key, "hash", "corr"), context);
    assertThrows(IllegalArgumentException.class,
        () -> new CommandRequest(key, " ", "corr"));
    assertThrows(IllegalArgumentException.class,
        () -> new CommandRequest(key, "hash", ""));
    assertThrows(NullPointerException.class,
        () -> new CommandRequest(key, null, "corr"));
    assertEquals(Optional.of(new PersonId("p-ana")),
        context.actor().person());
  }

  @Test
  void namesTheFactsOfTheHierarchyAndTheBlockers() {
    CardRef parent = new CardRef("card-2", "Mudança");
    List<DomainFact> facts = List.of(new CardParentChanged(AT, null, parent),
        new BlockerAdded(AT, parent), new BlockerRemoved(AT, parent),
        new ChecklistItemConverted(AT, "i-1", "Caixas", parent));

    List<String> types = new ArrayList<>();
    for (DomainFact fact : facts) {
      types.add(fact.type());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("card.parent-changed.v1", "card.blocker-added.v1",
        "card.blocker-removed.v1", "card.checklist-item-converted.v1"),
        types);
  }

  @Test
  void namesTheFactsOfTheRelations() {
    CardFact.RelationRef hiring = new CardFact.RelationRef("card-2", "PES-3",
        "Admissão", "b-pessoas", "Pessoas");
    List<DomainFact> facts = List.of(new CardFact.RelationAdded(AT, hiring),
        new CardFact.RelationRemoved(AT, hiring));

    List<String> types = new ArrayList<>();
    for (DomainFact fact : facts) {
      types.add(fact.type());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("card.relation-added.v1", "card.relation-removed.v1"),
        types);
  }

  @Test
  void namesTheFactsOfTheAssignee() {
    List<DomainFact> facts = List.of(
        new CardFact.CardAssigned(AT, "p-bruno", "Bruno Lima"),
        new CardFact.CardUnassigned(AT, "p-bruno"));

    List<String> types = new ArrayList<>();
    for (DomainFact fact : facts) {
      types.add(fact.type());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("card.assigned.v1", "card.unassigned.v1"), types);
  }

  @Test
  void namesTheFactsOfTheLegacyFieldsWithTheField() {
    List<LegacyFact> facts = List.of(
        new LegacyFact.CardLegacyStored(AT, "legacyProcess"),
        new LegacyFact.CardLegacyCleared(AT, "legacyStepOf"),
        new LegacyFact.BoardLegacyStored(AT, "legacyBindings"),
        new LegacyFact.BoardLegacyCleared(AT, "legacyBindings"));

    List<String> types = new ArrayList<>();
    List<String> fields = new ArrayList<>();
    for (LegacyFact fact : facts) {
      types.add(fact.type());
      fields.add(fact.field());
      assertEquals(AT, fact.occurrence());
    }

    assertEquals(List.of("card.legacy-stored.v1", "card.legacy-cleared.v1",
        "board.legacy-stored.v1", "board.legacy-cleared.v1"), types);
    assertEquals(List.of("legacyProcess", "legacyStepOf", "legacyBindings",
        "legacyBindings"), fields);
  }
}
