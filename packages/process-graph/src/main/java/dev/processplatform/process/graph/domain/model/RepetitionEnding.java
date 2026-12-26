package dev.processplatform.process.graph.domain.model;

/**
 * Por que a repetição de uma etapa acabou: todas as instâncias terminaram, a
 * condição de conclusão valeu, uma exceção interrompeu a etapa ou o caminho em
 * que ela estava foi encerrado.
 */
public enum RepetitionEnding {
  ALL_INSTANCES("all_instances"),
  COMPLETION_CONDITION("completion_condition"),
  INTERRUPTED("interrupted"),
  PATH_ENDED("path_ended");

  private final String value;

  RepetitionEnding(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
