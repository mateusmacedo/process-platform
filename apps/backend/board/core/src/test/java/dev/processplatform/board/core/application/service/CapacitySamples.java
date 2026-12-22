package dev.processplatform.board.core.application.service;

import static dev.processplatform.board.core.application.service.PurchasesBoard.DOING;
import static dev.processplatform.board.core.application.service.PurchasesBoard.DONE;
import static dev.processplatform.board.core.application.service.PurchasesBoard.ID;
import static dev.processplatform.board.core.application.service.PurchasesBoard.TODO;
import static dev.processplatform.board.core.application.service.PurchasesBoard.WORKSPACE;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.CapacityWait;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardCapacityWaits;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardMilestones;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.Column;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.Occurrence;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.WipLimit;

/** Cartões esperando vaga na coluna "Fazendo" para os testes (ADR 0042). */
final class CapacitySamples {

  static final String REVIEWING = "Em análise";
  static final String CHECKED = "Conferido";
  static final String APPROVED = "Aprovado";
  static final Duration TIMEOUT = Duration.ofHours(24);
  static final BoardBindingVersion WAITING = BindingSamples.version(ID,
      BindingSamples.REVIEW, 3,
      BindingSamples.waiting(TODO, new MilestoneColumn(REVIEWING, DOING),
          new MilestoneColumn(CHECKED, DOING),
          new MilestoneColumn(APPROVED, DONE)));

  private CapacitySamples() {
  }

  /** A posição {@code number} de uma coluna, a primeira em 1. */
  static Position position(long number) {
    Position position = Position.first();
    for (long step = 1; step < number; step++) {
      position = Position.after(position).orElseThrow();
    }
    return position;
  }

  /** O cartão em execução pela versão que espera a vaga, gravado na coluna. */
  static Card running(PurchasesBoard purchases, String id, ColumnId column,
      long number) {
    Card card = ExecutionSamples.running(PurchasesBoard.card(new CardId(id),
        column, number, position(number), "Cartão " + id), WAITING,
        "run-" + id);
    ExecutionSamples.store(purchases, card);
    return card;
  }

  /**
   * O cartão de "A fazer" esperando vaga em "Fazendo" desde {@code since},
   * pelo pedido {@code request}, com a espera na fila.
   */
  static Card waiting(PurchasesBoard purchases, String id, long number,
      Instant since, String request) {
    Card card = ExecutionSamples.running(PurchasesBoard.card(new CardId(id),
        TODO, number, position(number), "Cartão " + id), WAITING, "run-" + id);
    Card waiting = CardCapacityWaits.start(card,
        new CardMilestones.Target(new RunId("run-" + id), REVIEWING, DOING),
        new IdempotencyKey(request), "correlation-" + id, TIMEOUT,
        new Authorship(WORKSPACE, Actor.system(), since)).state();
    ExecutionSamples.store(purchases, waiting);
    purchases.waits.put(WORKSPACE, ID, waiting.capacityWait().orElseThrow());
    return waiting;
  }

  /** A coluna com o limite rígido e a ocupação dados. */
  static void strict(PurchasesBoard purchases, ColumnId column, int limit,
      int occupancy) {
    purchases.storeColumn(column, Optional.of(new WipLimit(limit, true)),
        false, false, occupancy);
  }

  /** Outro pedido mudou a ocupação da coluna, uma vez só. */
  static Runnable occupiedOnce(PurchasesBoard purchases, ColumnId column,
      int occupancy) {
    boolean[] done = {false};
    return () -> {
      if (done[0]) {
        return;
      }
      done[0] = true;
      Column current = purchases.columns.get(WORKSPACE, column);
      purchases.columns.put(WORKSPACE, new Column(current.id(),
          current.board(), current.name(), current.position(), current.wip(),
          current.hidden(), current.locked(), occupancy, current.cardsEnd(),
          current.revision().next()));
    };
  }

  static Occurrence bySystem(String card) {
    return new Occurrence(WORKSPACE.value(), card, "system",
        PurchasesBoard.NOW.toString());
  }

  /** A ocorrência da resposta ao pedido {@code event}, com a correlação. */
  static Occurrence answering(String card, String event,
      String correlation) {
    return bySystem(card).causedBy(new Causation(event, correlation));
  }

  /** O pedido de marco {@code event}, com a correlação dele. */
  static CardMilestones.Request request(String milestone, String event,
      String correlation) {
    return new CardMilestones.Request(milestone, new IdempotencyKey(event),
        correlation);
  }

  static CapacityWait waitOf(PurchasesBoard purchases, String card) {
    return purchases.cards.get(WORKSPACE, new CardId(card)).capacityWait()
        .orElseThrow();
  }
}
