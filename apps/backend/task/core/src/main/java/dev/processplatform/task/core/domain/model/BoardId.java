package dev.processplatform.task.core.domain.model;

public record BoardId(String value) {

  public BoardId {
    Texts.require(value, "o id do quadro");
  }
}
