package dev.processplatform.board.persistence;

/** O que o comando fez com o recurso; a repetição responde do mesmo jeito. */
public enum Outcome {
  CREATED,
  CHANGED,
  DELETED,
  EXECUTED
}
