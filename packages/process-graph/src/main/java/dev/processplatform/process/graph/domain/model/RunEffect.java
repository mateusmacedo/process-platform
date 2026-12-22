package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * O que um passo da execução produz, na ordem em que acontece (ADR 0039):
 * tarefas abertas, decisões tomadas com a regra que as escolheu, esperas,
 * exceções, marcos do quadro, fins e erros por nó. Em ordem, os efeitos são
 * também a trilha da execução.
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa e {@code name} o nome dela na
 * tela; o que pode faltar ({@code note}, {@code condition}) fica
 * {@code null}.
 */
public sealed interface RunEffect {

  /** Quem resolveu a etapa. */
  enum ResolvedBy {
    PERSON,
    ACTIVITY,
    DEADLINE,
    MESSAGE
  }

  /** A execução começou no Início do processo principal. */
  record ProcessStarted() implements RunEffect {
  }

  /**
   * Uma ficha parou numa etapa que pede ação: uma tarefa aberta para uma
   * pessoa ou uma espera (atividade, mensagem ou tempo).
   */
  record StepOpened(String step, String token, NodeKind kind, String name,
      RunStep.Waiting waiting) implements RunEffect {
  }

  /**
   * A etapa foi resolvida: concluída ou com as saídas escolhidas, com os
   * valores preenchidos como a trilha os mostra.
   */
  record StepResolved(String step, String name, ResolvedBy by,
      List<ExitTaken> exits, List<Entry> entries, String note)
      implements
        RunEffect {

    public StepResolved {
      exits = List.copyOf(exits);
      entries = List.copyOf(entries);
    }
  }

  /**
   * A decisão seguiu sozinha pelas condições: cada saída traz a condição que
   * a escolheu, ou nenhuma quando valeu o caminho padrão.
   */
  record DecisionTaken(String step, String name, List<ExitTaken> exits,
      boolean byDefault) implements RunEffect {

    public DecisionTaken {
      exits = List.copyOf(exits);
    }
  }

  /**
   * A regra não decidiu, e a escolha ficou com uma pessoa (ADR 0019), com o
   * motivo.
   */
  record DecisionLeftToPerson(String step, String name, String reason)
      implements
        RunEffect {
  }

  /** Uma exceção presa à etapa foi acionada. */
  record ExceptionRaised(String step, String name, String exception,
      String exceptionName, boolean interrupting, String note)
      implements
        RunEffect {
  }

  /** A execução entrou no canvas do subprocesso, com as entradas. */
  record SubprocessEntered(String step, String name,
      Map<String, Object> inputs) implements RunEffect {

    public SubprocessEntered {
      inputs = ordered(inputs);
    }
  }

  /** O subprocesso terminou, com as saídas calculadas. */
  record SubprocessFinished(String step, String name,
      Map<String, Object> outputs) implements RunEffect {

    public SubprocessFinished {
      outputs = ordered(outputs);
    }
  }

  /** A execução chegou a uma etapa com marco do quadro. */
  record MilestoneReached(String step, String name, String milestone)
      implements
        RunEffect {
  }

  /** Um caminho terminou, num Fim ou sem continuação. */
  record PathEnded(String step, String name, RunStep.Outcome outcome)
      implements
        RunEffect {
  }

  /** Não sobrou ficha: a execução terminou com o desfecho. */
  record ProcessFinished(RunStep.Outcome outcome) implements RunEffect {
  }

  /**
   * A ficha passou por um Laço: {@code pass} é a passagem contada, de 1 em
   * diante; até {@code maxPasses} ela segue por "Repetir", e na seguinte
   * ({@code exhausted}) segue por "Limite atingido" e o contador volta a zero.
   */
  record LoopPassed(String step, String name, int pass, int maxPasses,
      boolean exhausted) implements RunEffect {
  }

  /**
   * Um problema na etapa que não parou a execução, como uma entrada de
   * subprocesso que não pôde ser calculada.
   */
  record NodeProblem(String step, String name, String code, String message)
      implements
        RunEffect {
  }

  /** Uma saída seguida, com a condição que a escolheu, quando houve. */
  record ExitTaken(String id, String name, String condition) {

    public ExitTaken {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
    }
  }

  /** Um valor preenchido, como a trilha o mostra. */
  record Entry(String label, String text) {

    public Entry {
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(text, "text");
    }
  }

  private static Map<String, Object> ordered(Map<String, Object> values) {
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }
}
