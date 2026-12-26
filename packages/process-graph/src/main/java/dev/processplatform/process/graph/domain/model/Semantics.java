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
  private static final int FOURTH_NUMBER = 4;
  private static final int FIFTH_NUMBER = 5;
  private static final int SIXTH_NUMBER = 6;

  /** A semântica das versões publicadas antes do atributo. */
  public static final Semantics FIRST = new Semantics(FIRST_NUMBER);

  /**
   * A semântica que toda publicação nova grava.
   *
   * <p>
   * WHY: a sexta, porque o fim de término passou a encerrar o nível em que
   * está, a espera de tempo no meio do fluxo passou a seguir a definição dela e
   * a saída da execução filha passou a ler as entradas; as versões publicadas
   * antes seguem com a semântica gravada nelas.
   */
  public static final Semantics CURRENT = new Semantics(SIXTH_NUMBER);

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

  /**
   * O erro do BPMN é lançado, propagado entre os escopos e capturado na borda,
   * pelo fim de erro e pela falha definitiva da atividade.
   */
  public boolean runsErrorEvents() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * A escalação do BPMN é lançada pelo fim e pelo evento intermediário,
   * propagada entre os escopos e capturada na borda, sem parar o caminho que a
   * lançou.
   */
  public boolean runsEscalationEvents() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * O sinal do BPMN é difundido pelo fim e pelo evento intermediário e recebido
   * pela espera por evento e pela borda.
   */
  public boolean runsSignalEvents() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * A tarefa humana e a aprovação levam à pessoa os dados que a etapa enxerga
   * e o assunto, a prioridade, as instruções e o resultado esperado do
   * desenho.
   */
  public boolean briefsHumanTasks() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * O ciclo desenhado sem um Laço tem as voltas contadas na Convergência por
   * onde a volta entra, e para num incidente depois do máximo (ADR 0041).
   */
  public boolean limitsUndeclaredLoops() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * A tarefa humana e a aprovação abrem para os candidatos do desenho, e para
   * ninguém quando nenhum deles dá em alguém.
   */
  public boolean opensTasksToCandidates() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * A mensagem do BPMN é enviada pelo fim, pelo evento intermediário e pela
   * tarefa de envio, e recebida pela espera por evento, pela tarefa de
   * recebimento e pela borda.
   */
  public boolean runsMessageEvents() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * A mensagem casa também pelas chaves de correlação declaradas no processo,
   * que a primeira enviada ou recebida preenche ou que os dados do processo
   * dizem, na chave com assinatura. Sem chave declarada, casa só pelo nome.
   */
  public boolean correlatesMessages() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * A tarefa humana e a aprovação se repetem quando o desenho pede, uma
   * instância por item, por número ou por candidato.
   */
  public boolean repeatsAttendedSteps() {
    return number >= FOURTH_NUMBER;
  }

  /**
   * O relógio do evento de borda arma quando a atividade começa e dispara
   * sozinho, inclusive o do formato antigo; a pessoa deixa de registrar o que é
   * dele. Antes, a borda de tempo só era acionada por fora.
   */
  public boolean boundaryTimersFire() {
    return number >= FIFTH_NUMBER;
  }

  /**
   * A borda que a pessoa ou o relógio aciona vale para a atividade inteira:
   * tira todos os itens do "para cada" e a execução filha que a etapa espera.
   * Antes, ela tirava só a ficha do item e era recusada na etapa com execução
   * filha.
   */
  public boolean boundaryEndsWholeActivity() {
    return number >= FIFTH_NUMBER;
  }

  /**
   * O fim de término do BPMN encerra tudo o que está em curso no nível dele.
   * Antes, ele encerrava só o próprio caminho.
   */
  public boolean runsTerminateEvents() {
    return number >= SIXTH_NUMBER;
  }

  /**
   * O temporizador e a espera por evento esperam o tempo da definição de evento
   * deles, a data, a duração ou o ciclo. Antes, a espera de tempo só lia os
   * campos do próprio bloco, que continuam valendo no bloco sem definição.
   */
  public boolean runsTimerEvents() {
    return number >= SIXTH_NUMBER;
  }

  /**
   * A saída do subprocesso que roda como execução filha lê as entradas que ele
   * recebeu, como a validação oferece. Antes, a expressão que as usava não era
   * calculada, e a saída faltava.
   */
  public boolean childOutputsReadInputs() {
    return number >= SIXTH_NUMBER;
  }
}
