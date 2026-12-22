package dev.processplatform.process.graph.domain.model;

/**
 * Quanto um campo é exigido no tipo de nó: a falta de um obrigatório é erro;
 * a de um esperado é aviso (falta para operar, não para publicar); o
 * condicional é obrigatório quando o modo escolhido pede; o opcional pode
 * faltar.
 */
public enum Requirement {
  REQUIRED("required"),
  EXPECTED("expected"),
  CONDITIONAL("conditional"),
  OPTIONAL("optional");

  private final String value;

  Requirement(String value) {
    this.value = value;
  }

  public String value() {
    return value;
  }
}
