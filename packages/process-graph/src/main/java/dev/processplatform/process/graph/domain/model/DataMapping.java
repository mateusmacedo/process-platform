package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Um dado calculado por uma expressão: uma entrada ou uma saída de um
 * subprocesso, com o nome ({@code key}) pelo qual as expressões o leem.
 */
public record DataMapping(String id, String key, String expression) {

  public DataMapping {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(key, "key");
    Objects.requireNonNull(expression, "expression");
  }
}
