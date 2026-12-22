package dev.processplatform.run.core.domain.model;

/** A versão publicada do processo que a execução segue. */
public record ProcessRef(String processId, int version) {

  public ProcessRef {
    Texts.require(processId, "o id do processo");
    Texts.requirePositive(version, "a versão do processo");
  }
}
