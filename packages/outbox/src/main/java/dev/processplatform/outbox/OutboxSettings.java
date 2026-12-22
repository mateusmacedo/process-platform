package dev.processplatform.outbox;

import java.util.Objects;

/**
 * Onde o publicador e a varredura trabalham: a tabela do serviço, com a
 * outbox, e o barramento de domínio, pelo ARN do contrato SSM
 * ({@code events/domain-bus/arn}). A raiz de composição de cada aplicação de
 * gatilhos não HTTP produz o valor a partir da própria configuração.
 */
public record OutboxSettings(String tableName, String busArn) {

  public OutboxSettings {
    requireFilled(tableName, "tableName");
    requireFilled(busArn, "busArn");
  }

  private static void requireFilled(String value, String name) {
    Objects.requireNonNull(value, name);
    if (value.isBlank()) {
      throw new IllegalArgumentException(name + " não pode ser vazio");
    }
  }
}
