package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * De quem é o valor de uma chave de correlação.
 *
 * <p>
 * NOTE: por ora, sempre a execução. {@code ref} é {@code null} na própria
 * execução; na simulação, que percorre a versão chamada por dentro do
 * subprocesso, é o endereço dele, no lugar da execução filha.
 */
public record RunKeyOwner(Kind kind, String ref) {

  /** O que pode ser dono de um valor. */
  public enum Kind {
    RUN
  }

  /** A própria execução. */
  public static final RunKeyOwner RUN = new RunKeyOwner(Kind.RUN, null);

  public RunKeyOwner {
    Objects.requireNonNull(kind, "kind");
  }

  /** A execução filha simulada dentro do subprocesso. */
  static RunKeyOwner calledAt(String ref) {
    return new RunKeyOwner(Kind.RUN, ref);
  }

  /** O dono vive no subprocesso do endereço ou dentro dele. */
  boolean within(String scope) {
    return ref != null
        && (ref.equals(scope) || RunRefs.isWithin(ref, scope));
  }
}
