package dev.processplatform.assistance.consumer.evaluation;

/**
 * O livro-caixa não deixa gastar. A mensagem é fixa e não leva a causa de
 * terceiro.
 */
final class SpendRefused extends RuntimeException {

  private static final long serialVersionUID = 1L;

  SpendRefused(String reason) {
    super(reason);
  }
}
