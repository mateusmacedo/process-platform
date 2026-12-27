package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.ProcessStart;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Um vínculo por evento ativo e os Inícios que ele inscreveu, da versão do
 * processo que ele fixa.
 */
public record StartBinding(WorkspaceId workspace, BoardId board,
    BindingRef binding, ProcessRef process, String processName,
    Instant activatedAt, List<StartSubscription> starts) {

  /** O maior título de cartão que o quadro aceita. */
  static final int LONGEST_TITLE = 200;

  public StartBinding {
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(binding, "binding");
    Objects.requireNonNull(process, "process");
    Texts.require(processName, "o nome do processo");
    Objects.requireNonNull(activatedAt, "activatedAt");
    starts = List.copyOf(starts);
  }

  /** O vínculo ativado agora, com os Inícios por evento do processo. */
  public static StartBinding activated(WorkspaceId workspace, BoardId board,
      BindingRef binding, ProcessRef process, StartableProcess published,
      ExpressionEngine expressions, Instant at) {
    return new StartBinding(workspace, board, binding, process,
        published.name(), at, StartSubscription.of(
            ProcessStart.of(published.graph()), expressions, at));
  }

  /** A mesma ativação, com a contagem do tempo que a anterior já tinha. */
  public StartBinding keepingCountOf(StartBinding earlier) {
    return new StartBinding(workspace, board, binding, process, processName,
        activatedAt, starts.stream()
            .map(start -> start.keepingCountOf(earlier.starts)).toList());
  }

  /** Os Inícios por tempo que têm agendamento. */
  public List<StartSubscription> timers() {
    return starts.stream().filter(start -> start.clock().isPresent()).toList();
  }

  /** Os Inícios por tempo de {@code earlier} que não estão mais aqui. */
  public List<StartSubscription> timersGoneSince(StartBinding earlier) {
    List<String> kept = timers().stream().map(StartSubscription::node)
        .toList();
    return earlier.timers().stream()
        .filter(timer -> !kept.contains(timer.node())).toList();
  }

  /** A última ocorrência do Início entre as do quadro. */
  public Optional<LastStart> lastOf(StartSubscription start,
      List<LastStart> last) {
    return last.stream()
        .filter(occurred -> occurred.board().equals(board)
            && occurred.bindingKey().equals(binding.key())
            && occurred.node().equals(start.node()))
        .findFirst();
  }

  /**
   * Quantas vezes o Início por tempo já ocorreu com o agendamento que tem; a
   * contagem de outro agendamento não vale.
   */
  public int occurrencesOf(StartSubscription timer, List<LastStart> last) {
    Optional<Instant> since = timer.clock().map(StartClock::since);
    return lastOf(timer, last).flatMap(LastStart::count)
        .filter(count -> since.equals(Optional.of(count.since())))
        .map(LastStart.Count::occurrences).orElse(0);
  }

  /** O Início do nó, ainda com o relógio dado. */
  public Optional<StartSubscription> timer(String node, StartClock clock) {
    return timers().stream().filter(start -> start.node().equals(node))
        .filter(start -> start.clock().equals(Optional.of(clock))).findFirst();
  }

  public List<StartSubscription> listeningTo(EventDefinition.Type type,
      String eventName) {
    return starts.stream().filter(start -> start.listensTo(type, eventName))
        .toList();
  }

  /**
   * O título do cartão que o Início cria: o nome do processo e o do Início,
   * quando ele tem um. NOTE: nenhum valor do evento entra aqui.
   */
  String titleOf(StartSubscription start) {
    String title = start.name().isBlank()
        ? processName
        : processName + ": " + start.name();
    return title.length() <= LONGEST_TITLE
        ? title
        : title.substring(0, LONGEST_TITLE);
  }
}
