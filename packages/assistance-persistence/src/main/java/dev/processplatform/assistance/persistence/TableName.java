package dev.processplatform.assistance.persistence;

import java.util.Objects;

/** O nome da tabela do serviço, que cada aplicação lê da configuração dela. */
public record TableName(String value) {

  public TableName {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("value não pode ser vazio");
    }
  }
}
