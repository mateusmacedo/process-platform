package dev.playground.process.graph.domain.model;

/**
 * Como o nó sai: sem saída, por uma saída única, por uma porta por ramo,
 * pelos desfechos de uma espera (evento recebido e, com prazo, prazo
 * expirado) ou pelos pareceres de uma aprovação (aprovado e rejeitado).
 */
public enum OutputMode {
  NONE("none"),
  SINGLE("single"),
  BRANCHES("branches"),
  EVENTS("events"),
  VERDICTS("verdicts");

  private final String value;

  OutputMode(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
