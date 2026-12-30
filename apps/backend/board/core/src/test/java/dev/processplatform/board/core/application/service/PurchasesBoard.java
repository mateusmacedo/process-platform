package dev.processplatform.board.core.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardField;
import dev.processplatform.board.core.domain.model.CardFieldKind;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardFields;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardType;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.Color;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WipLimit;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * O quadro "Compras", já gravado uma vez, no workspace dos testes, com as
 * colunas "A fazer", "Fazendo" e "Feito", nessa ordem.
 */
final class PurchasesBoard {

  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final WorkspaceId OTHER_WORKSPACE = new WorkspaceId("w-2");
  static final BoardId ID = new BoardId("b-compras");
  static final Revision SAVED = new Revision(1);
  static final ColumnId TODO = new ColumnId("c-todo");
  static final ColumnId DOING = new ColumnId("c-doing");
  static final ColumnId DONE = new ColumnId("c-done");
  private static final Duration TIMEOUT = Duration.ofSeconds(5);

  static final Instant NOW = Instant.parse("2026-12-05T12:00:00Z");
  static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  static final CommandRequest REQUEST = new CommandRequest(
      new IdempotencyKey("key-1"), "hash-1", "correlation-1");

  final FactLog log = new FactLog();
  final InMemoryBoards boards = new InMemoryBoards(log);
  final InMemoryColumns columns = new InMemoryColumns(log);
  final InMemoryCardTypes cardTypes = new InMemoryCardTypes(log);
  final InMemoryCards cards = new InMemoryCards(boards, columns, cardTypes,
      log);
  final SimpleFieldsValidator validator = new SimpleFieldsValidator();
  final FixedGrants grants = new FixedGrants();
  final InMemoryBindings bindings = new InMemoryBindings(log);
  final InMemoryTasks tasks = new InMemoryTasks();
  final InMemoryCapacityWaits waits = new InMemoryCapacityWaits(cards,
      columns);
  final InMemoryStartOccurrences occurrences = new InMemoryStartOccurrences(
      cards, columns);

  PurchasesBoard() {
    boards.put(stored(0));
    Position first = Position.first();
    Position second = Position.after(first).orElseThrow();
    Position third = Position.after(second).orElseThrow();
    columns.put(WORKSPACE, column(TODO, "A fazer", first));
    columns.put(WORKSPACE, column(DOING, "Fazendo", second));
    columns.put(WORKSPACE, column(DONE, "Feito", third));
  }

  OccurrencePorts occurrencePorts() {
    return new OccurrencePorts(boards, columns, cards, bindings, waits,
        occurrences, NoWorkspaceDeleted.check());
  }

  /** A execução que os casos de uso reservam nos testes. */
  static RunId nextRun() {
    return new RunId("run-1");
  }

  static Column column(ColumnId id, String name, Position position) {
    return new Column(id, ID, name, position, Optional.empty(), false, false,
        0, Optional.empty(), SAVED);
  }

  /** Um cartão do quadro, já gravado uma vez, sem descrição. */
  static Card card(CardId id, ColumnId column, long number, Position position,
      String title) {
    return new Card(id, ID, column, number, position, title, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(),
        Optional.empty(), 0, SAVED);
  }

  /** Um cartão do quadro, já gravado uma vez, com pai, bloqueios e filhos. */
  static Card linked(CardId id, ColumnId column, long number, String title,
      Optional<CardId> parent, List<CardId> blockers, ChildCounts children) {
    return new Card(id, ID, column, number, Position.first(), title, "",
        Optional.empty(), CardFieldValues.none(), List.of(), Optional.empty(),
        Checklist.none(), Optional.empty(), parent, blockers, children, 0,
        SAVED);
  }

  /** O quadro com a coluna "Feito" como conclusão e as regras ligadas. */
  void storeRules(BoardRule... rules) {
    boards.put(new Board(ID, WORKSPACE, "Compras", CodePrefix.standard(),
        new BoardRules(Set.of(rules)), Optional.of(DONE), BoardLabels.none(),
        1, 0, SAVED));
  }

  static Board storedWithDoneColumn(ColumnId done) {
    return new Board(ID, WORKSPACE, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.of(done), BoardLabels.none(), 1, 0, SAVED);
  }

  /** Troca o estado da coluna gravada, mantendo nome, lugar e revisão. */
  void storeColumn(ColumnId id, Optional<WipLimit> wip, boolean hidden,
      boolean locked, int occupancy) {
    Column current = columns.get(WORKSPACE, id);
    columns.put(WORKSPACE, new Column(current.id(), current.board(),
        current.name(), current.position(), wip, hidden, locked, occupancy,
        current.cardsEnd(), current.revision()));
  }

  /** Outro pedido gravou a coluna: só a revisão dela avança. */
  void touchColumn(ColumnId id) {
    Column current = columns.get(WORKSPACE, id);
    columns.put(WORKSPACE, new Column(current.id(), current.board(),
        current.name(), current.position(), current.wip(), current.hidden(),
        current.locked(), current.occupancy(), current.cardsEnd(),
        current.revision().next()));
  }

  /** Outro pedido gravou o cartão: só a revisão dele avança. */
  void touchCard(CardId id) {
    Card current = cards.get(WORKSPACE, id);
    cards.put(WORKSPACE, new Card(current.id(), current.board(),
        current.column(), current.number(), current.position(),
        current.title(), current.description(), current.type(),
        current.fields(), current.labels(), current.due(),
        current.checklist(), current.assignee(), current.parent(),
        current.blockers(), current.relations(), current.children(),
        current.attachments(), current.archival(),
        current.revision().next()));
  }

  /** Outro pedido gravou o quadro: só a revisão dele avança. */
  void touchBoard() {
    Board current = boards.get(WORKSPACE, ID);
    boards.put(new Board(current.id(), current.workspace(), current.name(),
        current.codePrefix(), current.rules(), current.doneColumn(),
        current.labels(),
        current.nextNumber(), current.cardCount(),
        current.revision().next()));
  }

  static Board stored(long cardCount) {
    return new Board(ID, WORKSPACE, "Compras", CodePrefix.standard(),
        BoardRules.none(), Optional.empty(), BoardLabels.none(), cardCount + 1,
        cardCount, SAVED);
  }

  /** Onde, por quem e quando acontecem os fatos dos testes. */
  static Occurrence occurrence(String aggregateId) {
    return new Occurrence(WORKSPACE.value(), aggregateId,
        FixedGrants.ANA.value(), NOW.toString());
  }

  static BoardTarget boardTarget(Optional<Revision> expected) {
    return new BoardTarget(WORKSPACE, ID, expected, REQUEST);
  }

  static ColumnTarget columnTarget(ColumnId column,
      Optional<Revision> expected) {
    return new ColumnTarget(WORKSPACE, ID, column, expected, REQUEST);
  }

  static final CardTypeId ORDER = new CardTypeId("t-pedido");
  static final CardFields ORDER_FIELDS = new CardFields(List.of(
      new CardField("invoice", "Nota fiscal", CardFieldKind.TEXT, List.of(),
          Optional.empty(), true),
      new CardField("amount", "Valor", CardFieldKind.NUMBER, List.of(),
          Optional.empty(), false),
      new CardField("urgency", "Urgência", CardFieldKind.OPTIONS,
          List.of("baixa", "alta"), Optional.of("baixa"), false)));

  /** O tipo "Pedido", com a nota fiscal (obrigatória), o valor e a urgência. */
  static CardType orderType(int usage) {
    return new CardType(ORDER, ID, "Pedido", Color.INFO, ORDER_FIELDS, usage,
        NOW.minusSeconds(60), SAVED);
  }

  static <T> T await(Uni<T> uni) {
    return uni.await().atMost(TIMEOUT);
  }

  static BoardError assertFails(BoardError.Code code, Uni<?> uni) {
    BoardError error = assertFails(uni);
    assertEquals(code, error.code());
    return error;
  }

  static BoardError assertFails(Uni<?> uni) {
    return assertThrows(BoardError.class, () -> await(uni));
  }
}
