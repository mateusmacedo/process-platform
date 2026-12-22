package dev.processplatform.process.graph.domain.model;

/**
 * A semântica de execução com que uma versão foi publicada, fora do grafo e
 * do resumo dele (ADR 0043): o que cada número liga está nos métodos, e a
 * {@link #FIRST} abre como tarefa de pessoa tudo o que as seguintes executam
 * sozinhas.
 */
public record Semantics(int number) {

  private static final int FIRST_NUMBER = 1;
  private static final int SECOND_NUMBER = 2;
  private static final int THIRD_NUMBER = 3;

  /** A semântica das versões publicadas antes do atributo. */
  public static final Semantics FIRST = new Semantics(FIRST_NUMBER);

  /**
   * A semântica que toda publicação nova grava.
   *
   * <p>
   * WHY: a terceira, porque a tarefa automatizada e o envio de mensagem
   * deixaram de abrir tarefa de pessoa e passaram a executar a atividade do
   * catálogo (ADR 0044); as versões publicadas antes seguem com a semântica
   * gravada nelas, e as etapas delas continuam concluídas por pessoa.
   */
  public static final Semantics CURRENT = new Semantics(THIRD_NUMBER);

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

  /**
   * A tarefa automatizada e o envio de mensagem com atividade escolhida
   * executam a atividade do catálogo, sem tarefa de pessoa, e os campos do
   * resultado vêm da saída dela (ADR 0044).
   */
  public boolean runsCatalogActivities() {
    return number >= THIRD_NUMBER;
  }
}
