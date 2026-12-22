package dev.processplatform.process.graph.domain.model;

/**
 * Como o nó sai: sem saída, por uma saída única, por uma porta por ramo,
 * pelos desfechos de uma espera (evento recebido e, com prazo, prazo
 * expirado), pelos pareceres de uma aprovação (aprovado e rejeitado) ou
 * pelas passagens de um Laço (repetir e limite atingido).
 */
public enum OutputMode {
  NONE("none"),
  SINGLE("single"),
  BRANCHES("branches"),
  EVENTS("events"),
  VERDICTS("verdicts"),
  PASSES("passes");

  private final String value;

  OutputMode(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
