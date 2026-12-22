package dev.processplatform.task.core.domain.model;

public record RunId(String value) {

  public RunId {
    Texts.require(value, "o id da execução");
  }
}
