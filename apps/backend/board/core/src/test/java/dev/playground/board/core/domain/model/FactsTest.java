package dev.playground.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.Code;
import dev.playground.board.core.domain.model.BoardFact.BoardCreated;
import dev.playground.board.core.domain.model.BoardFact.BoardDeleted;
import dev.playground.board.core.domain.model.BoardFact.BoardRenamed;
import dev.playground.board.core.domain.model.BoardFact.BoardRuleDisabled;
import dev.playground.board.core.domain.model.BoardFact.BoardRuleEnabled;
import dev.playground.board.core.domain.model.BoardFact.CodePrefixChanged;
import dev.playground.board.core.domain.model.BoardFact.DoneColumnChosen;
import dev.playground.board.core.domain.model.BoardFact.DoneColumnCleared;
import dev.playground.board.core.domain.model.CardFact.CardCreated;
import dev.playground.board.core.domain.model.CardFact.CardDescriptionChanged;
import dev.playground.board.core.domain.model.CardFact.CardFieldsChanged;
import dev.playground.board.core.domain.model.CardFact.CardMoved;
import dev.playground.board.core.domain.model.CardFact.CardRetitled;
import dev.playground.board.core.domain.model.CardFact.CardTypeChanged;
import dev.playground.board.core.domain.model.CardFact.CardTypeCleared;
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
}
