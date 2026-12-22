package dev.processplatform.integration.persistence;

import java.util.Objects;

/**
 * O nome da tabela do {@code integration} no DynamoDB, lido da configuração.
 */
public record TableName(String value) {

  public TableName {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("value não pode ser vazio");
    }
  }
}
