package dev.playground.process.graph.domain.model;

import java.util.Objects;

/**
 * O que a execução não aceita, com código estável e mensagem pronta para a
 * tela, como as recusas do motor do navegador ({@code engine-result.ts}).
 * Volta como valor, nunca como exceção.
 */
public record RunRefusal(String code, String message) {

  private static final String WRONG_ACTION = "wrong-action";

  public static final RunRefusal MISSING_START = new RunRefusal(
      "missing-start", "O processo não tem um bloco Início.");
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
  public static final RunRefusal ENDLESS_LOOP = new RunRefusal(
      "endless-loop",
      "O processo entrou num laço sem nenhuma etapa que espere uma ação.");

  public RunRefusal {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
  }
}
