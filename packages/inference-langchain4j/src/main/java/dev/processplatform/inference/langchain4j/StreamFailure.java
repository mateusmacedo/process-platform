package dev.processplatform.inference.langchain4j;

/**
 * A falha que o fornecedor mandou como evento, depois de aceitar o pedido.
 *
 * <p>
 * NOTE: leva só o motivo da lista fechada, e nunca o texto do fornecedor.
 */
final class StreamFailure extends RuntimeException {

  private static final long serialVersionUID = 1L;

  private final String reason;
  private final boolean generated;

  StreamFailure(String reason, boolean generated) {
    super(reason);
    this.reason = reason;
    this.generated = generated;
  }

  String reason() {
    return reason;
  }

  /** Verdadeiro também quando não dá para afirmar que nada foi gerado. */
  boolean generated() {
    return generated;
  }
}
