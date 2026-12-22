package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * Intervalo de tempo de um prazo, de uma espera ou de um tempo limite: uma
 * quantidade numa unidade de relógio.
 *
 * <p>
 * NOTE: o valor guarda o que o documento traz, mesmo fora da regra; quem diz
 * se ele serve é {@link #isValid()}, e a validação do grafo aponta o que não
 * serve.
 */
public record Duration(double amount, String unit) {

  /** Maior quantidade aceita: um teto de bom senso, não regra de negócio. */
  public static final int MAX_AMOUNT = 999;

  public static final List<String> UNITS = List.of("minutes", "hours",
      "days", "weeks");

  public Duration {
    Objects.requireNonNull(unit, "unit");
  }

  /** Quantidade inteira de 1 a {@value #MAX_AMOUNT} numa unidade conhecida. */
  public boolean isValid() {
    return UNITS.contains(unit) && Numbers.isIntegerBetween(amount, 1,
        MAX_AMOUNT);
  }
}
