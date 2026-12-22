package dev.processplatform.process.graph.domain.model;

/**
 * Endereço de uma etapa na execução, como o motor do navegador o escreve
 * ({@code plan.ts}): os ids do caminho separados por {@code /}, do
 * subprocesso mais externo até a etapa. Na raiz é o próprio id do nó.
 *
 * <p>
 * NOTE: por causa do separador, um id de nó com {@code /} não é endereçável;
 * o editor nunca gera um assim.
 */
public final class RunRefs {

  static final String SEPARATOR = "/";
  private static final String EXIT_SEPARATOR = ":";

  private RunRefs() {
  }

  /** O endereço do nó {@code id} no nível de {@code scope} ou na raiz. */
  static String of(String scope, String id) {
    return scope == null ? id : scope + SEPARATOR + id;
  }

  /** O subprocesso que contém a etapa, ou {@code null} na raiz. */
  static String scopeOf(String ref) {
    int cut = ref.lastIndexOf(SEPARATOR);
    return cut < 0 ? null : ref.substring(0, cut);
  }

  /** O id do nó dentro do nível dele: o último trecho do endereço. */
  public static String idOf(String ref) {
    return ref.substring(ref.lastIndexOf(SEPARATOR) + 1);
  }

  /** A etapa fica dentro do subprocesso {@code scope}, a qualquer nível. */
  static boolean isWithin(String ref, String scope) {
    return ref.startsWith(scope + SEPARATOR);
  }

  /** Chave de uma saída percorrida: o endereço, {@code :} e o id da saída. */
  static String exitKey(String ref, String exitId) {
    return ref + EXIT_SEPARATOR + exitId;
  }
}
