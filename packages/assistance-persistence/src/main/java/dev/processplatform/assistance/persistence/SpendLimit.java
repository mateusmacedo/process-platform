package dev.processplatform.assistance.persistence;

/**
 * O teto de gasto de cada espaço por mês, em milionésimos de dólar, que cada
 * aplicação lê da configuração padrão desta lib.
 */
public record SpendLimit(long micros) {

  public SpendLimit {
    if (micros <= 0) {
      throw new IllegalArgumentException("o teto precisa ser maior que zero");
    }
  }
}
