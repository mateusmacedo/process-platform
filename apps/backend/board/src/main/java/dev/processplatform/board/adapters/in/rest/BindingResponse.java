package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.MilestoneColumn;

/**
 * O vínculo numa versão: o gatilho ({@code card.enteredColumn} de origem
 * {@code human}, a coluna e o filtro de tipo), a versão publicada do
 * processo, os marcos com a coluna de cada um, as colunas protegidas, a
 * mudança manual de coluna durante a execução, o que o marco faz na coluna
 * cheia pelo limite rígido ({@code wait}, esperar a vaga, ou {@code exceed},
 * passar do limite; {@code exceed} nas versões gravadas antes da opção),
 * quem gravou a versão, e
 * quando, e se ela está em uso ({@code active} falso na versão que a remoção
 * gravou, com quem removeu e quando).
 */
public record BindingResponse(String bindingKey, int version,
    TriggerResponse trigger, String processId, int processVersion,
    List<MilestoneResponse> milestones, List<String> guardedColumnIds,
    String manualColumnChangesDuringRun, String onAutomatedMoveAtCapacity,
    String activatedBy,
    String activatedAt, boolean active) {

  /** O gatilho; sem tipo do catálogo, {@code cardTypeId} é {@code null}. */
  public record TriggerResponse(String event, String origin, String columnId,
      String cardTypeMatch, @Schema(nullable = true) String cardTypeId) {
  }

  public record MilestoneResponse(String milestone, String columnId) {
  }

  static BindingResponse of(BoardBindingVersion binding) {
    BindingTerms terms = binding.terms();
    BindingTrigger trigger = terms.trigger();
    List<MilestoneResponse> milestones = new ArrayList<>();
    for (MilestoneColumn target : terms.milestones()) {
      milestones.add(new MilestoneResponse(target.milestone(),
          target.column().value()));
    }
    return new BindingResponse(binding.key().value(), binding.version(),
        new TriggerResponse(BindingTrigger.EVENT, BindingTrigger.ORIGIN,
            trigger.column().value(), trigger.cardType().kind().value(),
            trigger.cardType().type().map(CardTypeId::value).orElse(null)),
        terms.process().processId(), terms.process().number(), milestones,
        terms.guarded().stream().map(ColumnId::value).toList(),
        terms.manualChanges().value(), terms.atCapacity().value(),
        binding.activatedBy(),
        binding.activatedAt().toString(), binding.active());
  }
}
