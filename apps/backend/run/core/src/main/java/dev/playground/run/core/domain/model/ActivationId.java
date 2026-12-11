package dev.playground.run.core.domain.model;

public record ActivationId(String value) {

  public ActivationId {
    Texts.require(value, "o id da ativação");
  }
}
