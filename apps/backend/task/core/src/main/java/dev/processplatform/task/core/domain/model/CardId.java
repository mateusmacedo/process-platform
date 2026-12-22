package dev.processplatform.task.core.domain.model;

public record CardId(String value) {

  public CardId {
    Texts.require(value, "o id do cartão");
  }
}
