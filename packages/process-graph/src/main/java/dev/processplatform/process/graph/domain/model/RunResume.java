package dev.processplatform.process.graph.domain.model;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * As regras que decidem se uma execução pode começar numa etapa de espera
 * (a entrada de retomada do {@link Interpreter#resume}). A recusa volta com o
 * motivo, para a análise da migração mostrar a mesma razão.
 *
 * <p>
 * WHY: a retomada não passa pelo Início, então só aceita a etapa cuja ficha
 * única é segura: fora de bloco, fora de ramo paralelo e com uma espera que o
 * motor sabe reabrir sem ação de quem migrou.
 */
final class RunResume {

  private static final Pattern TOKEN_ID = Pattern
      .compile("token-([1-9]\\d{0,8})");

  private RunResume() {
  }

  /** O motivo da recusa, ou {@code null} quando a etapa aceita a retomada. */
  static RunRefusal refusal(RunLevel plan, RunPlace place, ResumeEntry entry) {
    if (!validTokenId(entry)) {
      return RunRefusal.RESUME_TOKEN;
    }
    if (place.scope() != null) {
      return RunRefusal.RESUME_INSIDE_BLOCK;
    }
    RunRefusal kind = kindRefusal(plan, place.step());
    if (kind != null) {
      return kind;
    }
    if (place.step().repeats()) {
      return RunRefusal.RESUME_REPETITION;
    }
    boolean waitsTime = place.step().waiting() == RunStep.Waiting.TIME;
    if (waitsTime && entry.dueAt() == null) {
      return RunRefusal.RESUME_DUE;
    }
    if (inParallelBranch(plan, place.step().id())) {
      return RunRefusal.RESUME_IN_PARALLEL;
    }
    return null;
  }

  private static boolean validTokenId(ResumeEntry entry) {
    Matcher matcher = TOKEN_ID.matcher(entry.activationId());
    if (!matcher.matches()) {
      return false;
    }
    int number = Integer.parseInt(matcher.group(1));
    return number >= RunState.FIRST_TOKEN && number < entry.nextToken();
  }

  private static RunRefusal kindRefusal(RunLevel plan, RunStep step) {
    return switch (step.kind()) {
      case TASK, HUMAN_TASK, APPROVAL -> null;
      case TIMER -> plan.semantics().timerWaitsByItself()
          ? null
          : RunRefusal.RESUME_SEMANTICS;
      case WAIT_EVENT -> plan.semantics().eventWaitsForSignal()
          ? null
          : RunRefusal.RESUME_SEMANTICS;
      case RECEIVE_TASK -> plan.semantics().runsMessageEvents()
          ? null
          : RunRefusal.RESUME_SEMANTICS;
      default -> RunRefusal.RESUME_KIND;
    };
  }

  /**
   * Vê se a etapa está entre a que abre ramos e a junção que os fecha, andando
   * para trás pelas saídas; a junção encerra o caminho, porque dali em diante a
   * ficha volta a ser uma só. O destino de uma decisão por evento também tem
   * fichas irmãs, até o primeiro evento ocorrer.
   */
  private static boolean inParallelBranch(RunLevel plan, String stepId) {
    Deque<String> pending = new ArrayDeque<>();
    Set<String> visited = new HashSet<>();
    pending.push(stepId);
    while (!pending.isEmpty()) {
      String current = pending.pop();
      for (RunStep candidate : plan.steps()) {
        if (!leadsTo(candidate, current) || !visited.add(candidate.id())) {
          continue;
        }
        boolean racing = candidate.kind() == NodeKind.EVENT_GATEWAY
            && current.equals(stepId);
        if (racing || RunForks.opensBranches(candidate)) {
          return true;
        }
        if (!candidate.isJoin()) {
          pending.push(candidate.id());
        }
      }
    }
    return false;
  }

  private static boolean leadsTo(RunStep step, String targetId) {
    return step.ways().stream()
        .anyMatch(way -> targetId.equals(way.target()));
  }
}
