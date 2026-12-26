package dev.processplatform.run.core.domain.model;

import java.util.Objects;
import java.util.Optional;

/**
 * O nível que um Fim de término encerrou e o que ele deixou sem terminar: as
 * etapas abertas, os itens de "para cada", as atividades em curso e as chegadas
 * que esperavam numa junção. Sem {@code subprocess}, o nível é o processo
 * inteiro.
 */
public record TerminatedScope(Optional<Subprocess> subprocess,
    int cancelledSteps, int cancelledItems, int cancelledActivities,
    int droppedArrivals) {

  public static final String PROCESS_LEVEL = "process";
  public static final String SUBPROCESS_LEVEL = "subprocess";

  public TerminatedScope {
    Objects.requireNonNull(subprocess,
        "sem subprocesso, o nível é um Optional vazio");
    requireCount(cancelledSteps);
    requireCount(cancelledItems);
    requireCount(cancelledActivities);
    requireCount(droppedArrivals);
  }

  /** O valor gravado do nível: o processo inteiro ou um subprocesso dele. */
  public String level() {
    return subprocess.isPresent() ? SUBPROCESS_LEVEL : PROCESS_LEVEL;
  }

  private static void requireCount(int count) {
    if (count < 0) {
      throw new IllegalArgumentException(
          "a contagem do término não pode ser negativa: " + count);
    }
  }

  /** O subprocesso encerrado: o endereço dele no desenho e o nome na tela. */
  public record Subprocess(String step, String name) {

    public Subprocess {
      Texts.require(step, "o subprocesso");
      Texts.require(name, "o nome do subprocesso");
    }
  }
}
