package dev.processplatform.process.adapters.out.persistence;

import java.util.Objects;

/**
 * O nome do bucket dos rascunhos do {@code process} no S3, que a raiz de
 * composição produz a partir da configuração.
 */
public record DraftsBucket(String value) {

  public DraftsBucket {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("value não pode ser vazio");
    }
  }
}
