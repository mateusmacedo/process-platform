package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BindingTriggerKind;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A versão nova do vínculo. Sem {@code trigger}, ele inicia quando uma pessoa
 * põe o cartão na coluna ({@code column}), e {@code startNodeId} diz por qual
 * Início sem gatilho, quando o processo tem mais de um. Com {@code event},
 * quem inicia são os Inícios por evento da versão, o cartão nasce em
 * {@code triggerColumnId} no tipo padrão, e o pedido não leva
 * {@code startNodeId} nem outro tipo de cartão.
 *
 * <p>
 * Sem {@code cardTypeMatch}, vale para qualquer tipo de cartão
 * ({@code any}); {@code catalog} pede o {@code cardTypeId}. Sem
 * {@code manualColumnChangesDuringRun}, a pessoa muda a coluna durante a
 * execução ({@code allowed}); sem {@code onAutomatedMoveAtCapacity}, o marco e
 * o cartão que nasce de um evento passam do limite rígido da coluna cheia
 * ({@code exceed}); marcos e colunas protegidas ausentes são vazios.
 */
public record BindingRequest(
    @Pattern(regexp = "column|event") String trigger,
    @NotBlank String triggerColumnId,
    @Pattern(regexp = "\\S+") @Size(max = MAX_ID) String startNodeId,
    @Pattern(regexp = "any|default|catalog") String cardTypeMatch,
    @Pattern(regexp = "\\S+") String cardTypeId,
    @NotBlank @Size(max = MAX_ID) String processId,
    @NotNull @Min(1) Integer processVersion,
    @Size(max = MAX_ITEMS) List<@NotNull @Valid MilestoneRequest> milestones,
    @Size(max = MAX_ITEMS) List<@NotBlank String> guardedColumnIds,
    @Pattern(regexp = "allowed|blocked") String manualColumnChangesDuringRun,
    @Pattern(regexp = "wait|exceed") String onAutomatedMoveAtCapacity) {

  static final int MAX_ID = 128;
  static final int MAX_ITEMS = 100;

  /** O marco do processo e a coluna para onde ele leva o cartão. */
  public record MilestoneRequest(@NotBlank String milestone,
      @NotBlank String columnId) {
  }

  BindingTerms toTerms() {
    return new BindingTerms(starter(),
        new ProcessVersionRef(processId, processVersion), milestoneColumns(),
        guarded(),
        ManualColumnChanges.of(Optional.ofNullable(manualColumnChangesDuringRun)
            .orElse(ManualColumnChanges.ALLOWED.value())),
        AutomatedMoveAtCapacity
            .of(Optional.ofNullable(onAutomatedMoveAtCapacity)
                .orElse(AutomatedMoveAtCapacity.EXCEED.value())));
  }

  private BindingTrigger starter() {
    ColumnId column = new ColumnId(triggerColumnId);
    if (BindingTriggerKind.EVENT.value().equals(trigger)) {
      requireNothingOfAColumn();
      return new BindingTrigger.ByEvent(column);
    }
    CardTypeMatch match = new CardTypeMatch(
        CardTypeMatch.Kind
            .of(Optional.ofNullable(cardTypeMatch).orElse("any")),
        Optional.ofNullable(cardTypeId).map(CardTypeId::new));
    return new BindingTrigger.ByColumn(column, match,
        Optional.ofNullable(startNodeId));
  }

  private void requireNothingOfAColumn() {
    if (startNodeId != null) {
      throw BoardError.invalidInput("O vínculo por evento começa pelos"
          + " inícios por evento da versão, sem escolher um");
    }
    boolean standardType = cardTypeMatch == null
        || CardTypeMatch.Kind.DEFAULT.value().equals(cardTypeMatch);
    if (cardTypeId != null || !standardType) {
      throw BoardError.invalidInput(
          "O cartão do vínculo por evento nasce no tipo padrão");
    }
  }

  private List<MilestoneColumn> milestoneColumns() {
    List<MilestoneColumn> targets = new ArrayList<>();
    if (milestones != null) {
      for (MilestoneRequest target : milestones) {
        targets.add(new MilestoneColumn(target.milestone(),
            new ColumnId(target.columnId())));
      }
    }
    return targets;
  }

  private List<ColumnId> guarded() {
    List<ColumnId> columns = new ArrayList<>();
    if (guardedColumnIds != null) {
      for (String column : guardedColumnIds) {
        columns.add(new ColumnId(column));
      }
    }
    return columns;
  }
}
