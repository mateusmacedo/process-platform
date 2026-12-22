package dev.processplatform.run.core.domain.model;

public record PersonId(String value) {

  public PersonId {
    Texts.require(value, "o id da pessoa");
  }
}
