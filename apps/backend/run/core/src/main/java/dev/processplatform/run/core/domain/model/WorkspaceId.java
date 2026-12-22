package dev.processplatform.run.core.domain.model;

public record WorkspaceId(String value) {

  public WorkspaceId {
    Texts.require(value, "o id do workspace");
  }
}
