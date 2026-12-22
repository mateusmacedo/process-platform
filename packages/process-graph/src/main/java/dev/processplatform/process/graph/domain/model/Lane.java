package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Raia do processo principal: o papel responsável pelos nós dentro dela. A
 * largura da coluna é apresentação e fica fora do modelo.
 */
public record Lane(String id, String name) {

  public Lane {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
  }
}
