package dev.playground.process.graph.domain.model;

/**
 * A semântica de execução com que uma versão foi publicada, fora do grafo e
 * do resumo dele (ADR 0043). Na {@link #FIRST} o temporizador e a espera por
 * evento abrem como tarefa de pessoa; a partir da {@link #CURRENT}, o
 * temporizador espera sozinho, a espera por evento espera um sinal e o
 * subprocesso que chama uma versão publicada vira execução filha.
 */
public record Semantics(int number) {

  private static final int FIRST_NUMBER = 1;
  private static final int SECOND_NUMBER = 2;

  /** A semântica das versões publicadas antes do atributo. */
  public static final Semantics FIRST = new Semantics(FIRST_NUMBER);

  /** A semântica que toda publicação nova grava. */
  public static final Semantics CURRENT = new Semantics(SECOND_NUMBER);

  public Semantics {
    if (number < FIRST_NUMBER) {
      throw new IllegalArgumentException(
          "a semântica começa em 1: " + number);
    }
  }

  /** A semântica gravada; a versão sem o atributo é da primeira. */
  public static Semantics of(Integer stored) {
    return stored == null ? FIRST : new Semantics(stored);
  }

  /** O temporizador vence pelo relógio, sem abrir tarefa de pessoa. */
  public boolean timerWaitsByItself() {
    return number >= SECOND_NUMBER;
  }

  /** A espera por evento espera um sinal, sem abrir tarefa de pessoa. */
  public boolean eventWaitsForSignal() {
    return number >= SECOND_NUMBER;
  }

  /**
   * O subprocesso que chama uma versão publicada executa como execução filha
   * (ADR 0043); o desenhado no próprio bloco segue embutido.
   */
  public boolean subprocessRunsAsChild() {
    return number >= SECOND_NUMBER;
  }
}
