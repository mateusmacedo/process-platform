package dev.processplatform.assistance.core.domain.model;

/** O que a pessoa, ou outra execução, pediu da sugestão em andamento. */
public enum SuggestionControl {
  RUNNING,
  /** Parar e ficar com o que já chegou. */
  STOP_REQUESTED,
  /** Cancelada ou já com desfecho: nada mais se grava nela. */
  ENDED
}
