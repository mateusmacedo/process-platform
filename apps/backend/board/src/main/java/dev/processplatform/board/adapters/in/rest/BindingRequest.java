package dev.processplatform.board.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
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
 * A versão nova do vínculo. Sem {@code cardTypeMatch}, vale para qualquer
 * tipo de cartão ({@code any}); {@code catalog} pede o {@code cardTypeId}.
 * Sem {@code manualColumnChangesDuringRun}, a pessoa muda a coluna durante a
 * execução ({@code allowed}); sem {@code onAutomatedMoveAtCapacity}, o marco
 * passa do limite rígido da coluna cheia ({@code exceed}); marcos e colunas
 * protegidas ausentes são vazios.
 */
public record BindingRequest(@NotBlank String triggerColumnId,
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
    CardTypeMatch match = new CardTypeMatch(
        CardTypeMatch.Kind
            .of(Optional.ofNullable(cardTypeMatch).orElse("any")),
        Optional.ofNullable(cardTypeId).map(CardTypeId::new));
    return new BindingTerms(
        new BindingTrigger(new ColumnId(triggerColumnId), match),
        new ProcessVersionRef(processId, processVersion), milestoneColumns(),
        guarded(),
        ManualColumnChanges.of(Optional.ofNullable(manualColumnChangesDuringRun)
            .orElse(ManualColumnChanges.ALLOWED.value())),
        AutomatedMoveAtCapacity
            .of(Optional.ofNullable(onAutomatedMoveAtCapacity)
                .orElse(AutomatedMoveAtCapacity.EXCEED.value())));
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
