package dev.processplatform.assistance.core.domain.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Uma página de leitura de outro serviço; sem {@code next}, é a última. */
public record PathExplanationPage<T>(List<T> items, Optional<String> next) {

  public PathExplanationPage {
    items = List.copyOf(items);
    Objects.requireNonNull(next, "next");
  }
}
