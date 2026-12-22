package dev.processplatform.board.core.application.service;

import java.time.Instant;
import java.util.List;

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
    return terms(new BindingTrigger(trigger, CardTypeMatch.any()),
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
    return new BindingTerms(new BindingTrigger(trigger, CardTypeMatch.any()),
        PROCESS, List.of(milestones), List.of(), ManualColumnChanges.ALLOWED,
        AutomatedMoveAtCapacity.WAIT);
  }

  public static BoardBindingVersion version(BoardId board, BindingKey key,
      int version, BindingTerms terms) {
    return new BoardBindingVersion(board, key, version, terms, AUTHOR,
        ACTIVATED_AT);
  }

  /** A versão inativa que a remoção gravou. */
  public static BoardBindingVersion removed(BoardId board, BindingKey key,
      int version, BindingTerms terms) {
    return new BoardBindingVersion(board, key, version, terms, AUTHOR,
        ACTIVATED_AT, false);
  }
}
