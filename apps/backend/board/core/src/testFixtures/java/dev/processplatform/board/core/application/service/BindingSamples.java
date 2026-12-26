package dev.processplatform.board.core.application.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;

/** Vínculos prontos para os testes do núcleo e da aplicação. */
public final class BindingSamples {

  public static final BindingKey REVIEW = new BindingKey("contract-review");
  public static final ProcessVersionRef PROCESS = new ProcessVersionRef(
      "proc-contratos", 5);
  public static final String AUTHOR = "p-ana";
  public static final Instant ACTIVATED_AT = Instant
      .parse("2026-12-05T11:00:00Z");

  private BindingSamples() {
  }

  /** O vínculo de qualquer tipo de cartão, sem colunas protegidas. */
  public static BindingTerms terms(ColumnId trigger,
      MilestoneColumn... milestones) {
    return terms(new BindingTrigger.ByColumn(trigger, CardTypeMatch.any()),
        milestones);
  }

  public static BindingTerms terms(BindingTrigger trigger,
      MilestoneColumn... milestones) {
    return new BindingTerms(trigger, PROCESS, List.of(milestones), List.of(),
        ManualColumnChanges.ALLOWED);
  }

  /** O vínculo cujo marco espera a vaga da coluna cheia (ADR 0042). */
  public static BindingTerms waiting(ColumnId trigger,
      MilestoneColumn... milestones) {
    return new BindingTerms(
        new BindingTrigger.ByColumn(trigger, CardTypeMatch.any()),
        PROCESS, List.of(milestones), List.of(), ManualColumnChanges.ALLOWED,
        AutomatedMoveAtCapacity.WAIT);
  }

  public static BoardBindingVersion version(BoardId board, BindingKey key,
      int version, BindingTerms terms) {
    return new BoardBindingVersion(board, key, version, terms, AUTHOR,
        ACTIVATED_AT);
  }

  /** O vínculo por evento, cujo cartão nasce em {@code birth}. */
  public static BindingTerms byEvent(ColumnId birth,
      MilestoneColumn... milestones) {
    return terms(new BindingTrigger.ByEvent(birth), milestones);
  }

  /** A versão em uso de um vínculo por evento, com os Inícios que ela ouve. */
  public static BoardBindingVersion byEvent(BoardId board, BindingKey key,
      int version, BindingTerms terms, ProcessStart... starts) {
    return new BoardBindingVersion(board, key, version, terms, AUTHOR,
        ACTIVATED_AT, true, List.of(starts));
  }

  public static ProcessStart timer(String nodeId) {
    return new ProcessStart(nodeId, "Todo mês", ProcessStart.Kind.TIMER,
        Optional.of("def-" + nodeId), Optional.empty());
  }

  public static ProcessStart signal(String nodeId, String signal) {
    return new ProcessStart(nodeId, "Mercado abriu", ProcessStart.Kind.SIGNAL,
        Optional.of("def-" + nodeId), Optional.of(signal));
  }

  public static ProcessStart message(String nodeId, String message) {
    return new ProcessStart(nodeId, "Pedido chegou",
        ProcessStart.Kind.MESSAGE, Optional.of("def-" + nodeId),
        Optional.of(message));
  }

  /** A versão inativa que a remoção gravou. */
  public static BoardBindingVersion removed(BoardId board, BindingKey key,
      int version, BindingTerms terms) {
    return new BoardBindingVersion(board, key, version, terms, AUTHOR,
        ACTIVATED_AT, false);
  }
}
