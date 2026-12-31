package dev.processplatform.board.core.domain.model;

import java.util.LinkedHashSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.BoardError;

/**
 * O que uma versão do vínculo diz: o gatilho, a versão publicada do processo,
 * os marcos que movem o cartão (o que fica fora da lista não move), as
 * colunas protegidas, a mudança manual de coluna durante a execução e o que
 * o marco faz na coluna cheia ({@link AutomatedMoveAtCapacity}). Uma
 * execução principal por cartão é regra do cartão ({@link CardRunning}).
 */
public record BindingTerms(BindingTrigger trigger, ProcessVersionRef process,
    List<MilestoneColumn> milestones, List<ColumnId> guarded,
    ManualColumnChanges manualChanges, AutomatedMoveAtCapacity atCapacity) {

  public BindingTerms {
    Objects.requireNonNull(trigger, "trigger");
    Objects.requireNonNull(process, "process");
    Objects.requireNonNull(manualChanges, "manualChanges");
    Objects.requireNonNull(atCapacity, "atCapacity");
    milestones = List.copyOf(milestones);
    guarded = List.copyOf(guarded);
    if (repeatsMilestone(milestones)) {
      throw BoardError.invalidInput(
          "Cada marco aparece uma vez só nos marcos do vínculo");
    }
    if (new HashSet<>(guarded).size() != guarded.size()) {
      throw BoardError.invalidInput(
          "Cada coluna aparece uma vez só nas colunas protegidas do vínculo");
    }
  }

  /** Os termos que passam do limite na coluna cheia, como antes da opção. */
  public BindingTerms(BindingTrigger trigger, ProcessVersionRef process,
      List<MilestoneColumn> milestones, List<ColumnId> guarded,
      ManualColumnChanges manualChanges) {
    this(trigger, process, milestones, guarded, manualChanges,
        AutomatedMoveAtCapacity.EXCEED);
  }

  /** Diz se o marco espera a vaga da coluna cheia pelo limite rígido. */
  public boolean waitsAtCapacity() {
    return atCapacity == AutomatedMoveAtCapacity.WAIT;
  }

  /** As chaves dos marcos que o vínculo liga a uma coluna, na ordem dele. */
  public List<String> milestoneKeys() {
    List<String> keys = new ArrayList<>();
    for (MilestoneColumn target : milestones) {
      keys.add(target.milestone());
    }
    return List.copyOf(keys);
  }

  /** A coluna que o vínculo liga ao marco; vazio quando o marco não tem. */
  public Optional<ColumnId> columnOf(String milestone) {
    for (MilestoneColumn target : milestones) {
      if (target.milestone().equals(milestone)) {
        return Optional.of(target.column());
      }
    }
    return Optional.empty();
  }

  /** As colunas que o vínculo cita: a do gatilho, as dos marcos e as travadas. */
  public Set<ColumnId> referencedColumns() {
    Set<ColumnId> referenced = new LinkedHashSet<>();
    referenced.add(trigger.column());
    for (MilestoneColumn milestone : milestones) {
      referenced.add(milestone.column());
    }
    referenced.addAll(guarded);
    return referenced;
  }

  public boolean guards(ColumnId column) {
    return guarded.contains(column);
  }

  /**
   * Diz se o vínculo cita a coluna: como gatilho, como destino de um marco ou
   * como coluna protegida.
   */
  public boolean references(ColumnId column) {
    if (trigger.column().equals(column) || guards(column)) {
      return true;
    }
    return milestoneAt(column).isPresent();
  }

  private Optional<String> milestoneAt(ColumnId column) {
    for (MilestoneColumn target : milestones) {
      if (target.column().equals(column)) {
        return Optional.of(target.milestone());
      }
    }
    return Optional.empty();
  }

  private static boolean repeatsMilestone(List<MilestoneColumn> targets) {
    Set<String> seen = new HashSet<>();
    for (MilestoneColumn target : targets) {
      if (!seen.add(target.milestone())) {
        return true;
      }
    }
    return false;
  }
}
