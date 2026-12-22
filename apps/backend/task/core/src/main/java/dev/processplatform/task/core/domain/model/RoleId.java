package dev.processplatform.task.core.domain.model;

/**
 * O papel do workspace, pelo ID que o {@code access} dá a ele; o nome do papel
 * muda, o ID não.
 */
public record RoleId(String value) {

  public RoleId {
    Texts.require(value, "o id do papel");
  }
}
