package dev.processplatform.task.core.domain.model;

/** A versão publicada do processo que a execução da tarefa segue. */
public record ProcessRef(String processId, int version) {

  public ProcessRef {
    Texts.require(processId, "o id do processo");
    if (version < 1) {
      throw new IllegalArgumentException(
          "a versão do processo precisa ser positiva: " + version);
    }
  }
}
