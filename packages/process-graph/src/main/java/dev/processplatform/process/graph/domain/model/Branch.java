package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Um caminho de saída de uma decisão ou de uma abertura; o {@code id} também
 * é o id da porta de saída dele.
 *
 * <p>
 * NOTE: {@code condition} (expressão CEL) e {@code description} podem faltar.
 */
public record Branch(String id, String label, String condition,
    String description) {

  public Branch {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(label, "label");
  }

  public static Branch named(String id, String label) {
    return new Branch(id, label, null, null);
  }

  public Branch withCondition(String newCondition) {
    return new Branch(id, label, newCondition, description);
  }
}
