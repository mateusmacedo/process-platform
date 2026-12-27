package dev.processplatform.run.core.domain.model;

/** Por que o agendamento de um Início por tempo acabou. */
public enum TimerEnd {
  /** A data já ocorreu ou o ciclo chegou à última ocorrência. */
  EXHAUSTED("exhausted"),
  /** Outra versão do vínculo ficou no lugar da que o armou. */
  REPLACED("replaced"),
  /** O vínculo foi removido. */
  REMOVED("removed"),
  /** O workspace foi excluído. */
  WORKSPACE_DELETED("workspace_deleted");

  private final String value;

  TimerEnd(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
