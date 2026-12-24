package dev.processplatform.task.core.domain.model;

/**
 * O agrupamento do diretório do workspace, pelo ID que o {@code access} dá a
 * ele; o nome muda, o ID não.
 */
public record GroupId(String value) {

  public GroupId {
    Texts.require(value, "o id do agrupamento");
  }
}
