package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que a execução não aceita, com código estável e mensagem pronta para a
 * tela, como as recusas do motor do navegador ({@code engine-result.ts}).
 * Volta como valor, nunca como exceção.
 */
public record RunRefusal(String code, String message) {

  /** O código da mensagem com outro valor numa chave que a execução tem. */
  public static final String CORRELATION_MISMATCH = "correlation-mismatch";
  /** O código da mensagem sem o valor de uma chave que ela deveria levar. */
  public static final String CORRELATION_NOT_EXTRACTED = "correlation-not-extracted";

  private static final String WRONG_ACTION = "wrong-action";
  private static final String BY_EVENT = "start-by-event";

  public static final RunRefusal MISSING_START = new RunRefusal(
      "missing-start", "O processo não tem um bloco Início.");
  public static final RunRefusal START_NOT_CHOSEN = new RunRefusal(
      "start-not-chosen",
      "O processo tem mais de um Início. Escolha por qual começar.");
  public static final RunRefusal ONLY_EVENT_STARTS = new RunRefusal(BY_EVENT,
      "Este processo só começa quando um evento dele ocorre.");
  public static final RunRefusal START_BY_EVENT = new RunRefusal(BY_EVENT,
      "Este Início só começa quando o evento dele ocorre.");
  public static final RunRefusal UNKNOWN_START = new RunRefusal(
      "unknown-start", "Este Início não existe no processo.");
  public static final RunRefusal UNKNOWN_START_EVENT = new RunRefusal(
      "unknown-start-event", "Este Início não espera este evento.");
  public static final RunRefusal NOT_RUNNING = new RunRefusal("not-running",
      "O processo não está em andamento.");
  public static final RunRefusal UNKNOWN_TOKEN = new RunRefusal(
      "unknown-token", "Esta etapa não está mais ativa.");
  public static final RunRefusal UNKNOWN_STEP = new RunRefusal(
      "unknown-step", "Esta etapa não existe no roteiro do processo.");
  public static final RunRefusal NOT_ACTIONABLE = new RunRefusal(
      "not-actionable", "Esta etapa não espera uma ação agora.");
  public static final RunRefusal CHOICE_EXPECTED = new RunRefusal(
      WRONG_ACTION, "Esta etapa pede a escolha de um caminho.");
  public static final RunRefusal NOTHING_TO_CHOOSE = new RunRefusal(
      WRONG_ACTION, "Esta etapa não tem caminhos para escolher.");
  public static final RunRefusal NOT_AN_ACTIVITY = new RunRefusal(
      WRONG_ACTION, "Esta etapa não é uma atividade.");
  public static final RunRefusal NO_DEADLINE = new RunRefusal(WRONG_ACTION,
      "Esta etapa não tem prazo que vença.");
  public static final RunRefusal NO_MESSAGE = new RunRefusal(WRONG_ACTION,
      "Esta etapa não espera uma mensagem.");
  public static final RunRefusal MESSAGE_NOT_AWAITED = new RunRefusal(
      "message-not-awaited", "Esta etapa não espera esta mensagem.");
  public static final RunRefusal ONE_EXIT_ONLY = new RunRefusal("exit-count",
      "Escolha um único caminho.");
  public static final RunRefusal SOME_EXIT_NEEDED = new RunRefusal(
      "exit-count", "Escolha ao menos um caminho.");
  public static final RunRefusal INVALID_EXIT = new RunRefusal("invalid-exit",
      "Este caminho não existe nesta etapa.");
  public static final RunRefusal NOTE_REQUIRED = new RunRefusal(
      "note-required", "Informe o motivo da rejeição.");
  public static final RunRefusal UNKNOWN_EVENT = new RunRefusal(
      "unknown-event", "Esta exceção não existe nesta etapa.");
  public static final RunRefusal NOT_BY_TIME = new RunRefusal(
      "unknown-event", "Esta exceção não vence por tempo.");
  public static final RunRefusal THROWN_ONLY = new RunRefusal("thrown-only",
      "Esta exceção só é acionada quando o erro dela é lançado.");
  public static final RunRefusal OCCURRENCE_ONLY = new RunRefusal(
      "thrown-only",
      "Este evento de borda só dispara quando o sinal ou a mensagem dele "
          + "chega.");
  public static final RunRefusal CLOCK_ONLY = new RunRefusal("by-clock-only",
      "Este evento de borda dispara sozinho, quando o tempo dele vence.");
  public static final RunRefusal TIMER_NOT_ARMED = new RunRefusal(
      "timer-not-armed",
      "O relógio deste evento de borda não está armado nesta ativação.");
  public static final RunRefusal STEP_TIMER_NOT_ARMED = new RunRefusal(
      "timer-not-armed",
      "O tempo desta etapa não foi calculado, e ela espera uma pessoa.");
  public static final RunRefusal RESUME_KIND = new RunRefusal("resume-kind",
      "Só tarefa humana, aprovação, espera por evento, recebimento de "
          + "mensagem e temporizador aceitam receber uma execução migrada.");
  public static final RunRefusal RESUME_INSIDE_BLOCK = new RunRefusal(
      "resume-inside-block",
      "A etapa está dentro de um bloco (subprocesso, para cada ou laço).");
  public static final RunRefusal RESUME_IN_PARALLEL = new RunRefusal(
      "resume-in-parallel",
      "A etapa está num ramo paralelo, à espera dos outros ramos.");
  public static final RunRefusal RESUME_SEMANTICS = new RunRefusal(
      "resume-semantics",
      "A etapa espera de outro jeito nesta versão do processo.");
  public static final RunRefusal RESUME_TOKEN = new RunRefusal("resume-token",
      "A ficha da execução migrada não tem um número válido.");
  public static final RunRefusal RESUME_DUE = new RunRefusal("resume-due",
      "A espera de tempo da execução migrada não tem prazo.");
  public static final RunRefusal ENDLESS_LOOP = new RunRefusal(
      "endless-loop",
      "O processo entrou num laço sem nenhuma etapa que espere uma ação.");
  public static final RunRefusal RESUME_REPETITION = new RunRefusal(
      "resume-repetition",
      "A etapa se repete nesta versão do processo, e uma execução migrada não "
          + "traz as instâncias dela.");

  public RunRefusal {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
  }

  /** {@code keys} são os nomes das chaves, e nunca os valores. */
  static RunRefusal correlationMismatch(List<String> keys) {
    return new RunRefusal(CORRELATION_MISMATCH,
        "Esta mensagem é de outra execução: o valor não é o mesmo em "
            + String.join(", ", keys) + ".");
  }

  /** {@code properties} são os nomes das propriedades de correlação. */
  static RunRefusal correlationNotExtracted(List<String> properties) {
    return new RunRefusal(CORRELATION_NOT_EXTRACTED,
        "A mensagem não traz um valor que sirva em "
            + String.join(", ", properties) + ".");
  }
}
