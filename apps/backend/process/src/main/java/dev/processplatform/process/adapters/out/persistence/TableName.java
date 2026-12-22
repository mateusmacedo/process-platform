package dev.processplatform.process.adapters.out.persistence;

import java.util.Objects;

/**
 * O nome da tabela do {@code process} no DynamoDB, que a raiz de composição
 * produz a partir da configuração.
 */
public record TableName(String value) {

  public TableName {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("value não pode ser vazio");
    }
  }
}
