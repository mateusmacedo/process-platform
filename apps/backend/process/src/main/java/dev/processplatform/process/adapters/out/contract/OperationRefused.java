package dev.processplatform.process.adapters.out.contract;

/**
 * Uma operação do arquivo que não pode ser importada; as demais seguem. A
 * mensagem é o motivo que a lista mostra.
 */
final class OperationRefused extends RuntimeException {

  private static final long serialVersionUID = 1L;

  OperationRefused(String reason) {
    super(reason);
  }
}
