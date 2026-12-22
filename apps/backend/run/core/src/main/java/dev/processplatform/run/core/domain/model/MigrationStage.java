package dev.processplatform.run.core.domain.model;

import java.util.List;

/**
 * Os passos da migração de uma execução, em ordem. Antes de {@code SWAPPED}
 * a migração ainda pode parar e devolver a execução antiga; depois dele só
 * avança.
 *
 * <p>
 * NOTE: {@code SWAPPED} é o ponto sem volta: a confirmação do board de que a
 * reserva do cartão já é da execução nova.
 */
public enum MigrationStage {
  REQUESTED,
  PAUSING,
  PREPARED,
  SWAP_REQUESTED,
  SWAPPED,
  OLD_CLOSED,
  STARTED,
  DONE,
  ABORTED,
  FAILED;

  private static final List<MigrationStage> FLOW = List.of(REQUESTED, PAUSING,
      PREPARED, SWAP_REQUESTED, SWAPPED, OLD_CLOSED, STARTED, DONE);

  public boolean terminal() {
    return this == DONE || this == ABORTED || this == FAILED;
  }

  /** Antes do ponto sem volta: ainda dá para parar e devolver a antiga. */
  public boolean beforeSwap() {
    return compareTo(SWAPPED) < 0 && !terminal();
  }

  /** O passo seguinte no fluxo feliz, ou vazio se é terminal. */
  public MigrationStage next() {
    int index = FLOW.indexOf(this);
    if (index < 0 || index == FLOW.size() - 1) {
      throw MigrationError.transitionRefused(
          "A migração não tem passo seguinte depois de " + this + ".");
    }
    return FLOW.get(index + 1);
  }

  public boolean isFlowStage() {
    return FLOW.contains(this);
  }
}
