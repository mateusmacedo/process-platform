package dev.playground.run.core.domain.model;

public record RunId(String value) {

  public RunId {
    Texts.require(value, "o id da execução");
  }
}
