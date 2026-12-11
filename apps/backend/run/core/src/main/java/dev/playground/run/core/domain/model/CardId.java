package dev.playground.run.core.domain.model;

public record CardId(String value) {

  public CardId {
    Texts.require(value, "o id do cartão");
  }
}
