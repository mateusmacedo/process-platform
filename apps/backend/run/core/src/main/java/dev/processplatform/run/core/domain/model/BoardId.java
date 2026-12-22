package dev.processplatform.run.core.domain.model;

public record BoardId(String value) {

  public BoardId {
    Texts.require(value, "o id do quadro");
  }
}
