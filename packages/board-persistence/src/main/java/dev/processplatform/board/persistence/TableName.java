package dev.processplatform.board.persistence;

import java.util.Objects;

/**
 * O nome da tabela do {@code board} no DynamoDB, que a raiz de composição de
 * cada aplicação produz a partir da própria configuração.
 *
 * <p>
 * NOTE: um record, e não um mapeamento de configuração, para cada aplicação
 * validar só as chaves que ela lê: a API tem o bucket dos anexos, e o
 * consumidor do stream, não.
 */
public record TableName(String value) {

  public TableName {
    Objects.requireNonNull(value, "value");
    if (value.isBlank()) {
      throw new IllegalArgumentException("value não pode ser vazio");
    }
  }
}
