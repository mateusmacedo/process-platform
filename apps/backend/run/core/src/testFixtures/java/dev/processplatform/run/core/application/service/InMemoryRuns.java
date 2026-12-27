package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.MessageListening;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListening;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: a mudança nunca chega sem nada a gravar, a
 * criação recusa a execução que já existe e a gravação confere a revisão, as
 * duas com {@code conflict}. Guarda os fatos e os contextos na ordem das
 * gravações. A lista segue a ordem dos índices, e o cursor é a posição da
 * página seguinte.
 */
public class InMemoryRuns implements Runs {

  private final Map<WorkspaceId, Map<RunId, ProcessRun>> stored = new LinkedHashMap<>();
  private final List<RunFact> facts = new ArrayList<>();
  private final List<CommandContext> contexts = new ArrayList<>();
  private final java.util.Map<String, Receipt> receipts = new java.util.HashMap<>();
  private Runnable interference = () -> {
  };
  private int writes;

  public void put(WorkspaceId workspace, ProcessRun run) {
    of(workspace).put(run.id(), run);
  }

  public ProcessRun get(WorkspaceId workspace, RunId id) {
    return of(workspace).get(id);
  }

  /** As execuções guardadas do workspace, na ordem em que entraram. */
  public List<ProcessRun> all(WorkspaceId workspace) {
    return List.copyOf(of(workspace).values());
  }

  /** Esquece as execuções, os fatos, os contextos e os recibos guardados. */
  public void clear() {
    stored.clear();
    facts.clear();
    contexts.clear();
    receipts.clear();
    writes = 0;
  }

  /** Outro pedido que grava a mesma execução logo antes de cada gravação. */
  public void interfere(Runnable change) {
    interference = change;
  }

  /** Grava a execução de novo, sem mudança, só avançando a revisão. */
  public void touch(WorkspaceId workspace, RunId id) {
    put(workspace, revised(get(workspace, id)));
  }

  public List<RunFact> facts() {
    return List.copyOf(facts);
  }

  public List<CommandContext> contexts() {
    return List.copyOf(contexts);
  }

  public int writes() {
    return writes;
  }

  @Override
  public Uni<ProcessRun> find(WorkspaceId workspace, RunId id) {
    return Uni.createFrom().item(() -> of(workspace).get(id));
  }

  /**
   * O recibo de idempotência como o {@code CommandRecords}: a mesma chave com o
   * mesmo resumo devolve o resultado guardado, sem gravar nada; com outro
   * resumo, recusa.
   */
  private record Receipt(String requestHash, ProcessRun result) {
  }

  @Override
  public Uni<ProcessRun> create(WorkspaceId workspace,
      Change<ProcessRun> creation, CommandContext context) {
    return Uni.createFrom().item(() -> {
      ProcessRun replayed = replayed(context);
      if (replayed != null) {
        return replayed;
      }
      begin(creation);
      if (of(workspace).containsKey(creation.state().id())) {
        throw RunError.conflict("A execução já existe");
      }
      return receipted(commit(workspace, creation, context), context);
    });
  }

  private ProcessRun replayed(CommandContext context) {
    Receipt receipt = receipts.get(context.key().value());
    if (receipt == null) {
      return null;
    }
    if (!receipt.requestHash().equals(context.requestHash())) {
      throw RunError
          .idempotencyKeyReused("A chave já foi usada com outro pedido");
    }
    return receipt.result();
  }

  private ProcessRun receipted(ProcessRun saved, CommandContext context) {
    receipts.put(context.key().value(),
        new Receipt(context.requestHash(), saved));
    return saved;
  }

  @Override
  public Uni<ProcessRun> save(WorkspaceId workspace, Change<ProcessRun> change,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      ProcessRun replayed = replayed(context);
      if (replayed != null) {
        return replayed;
      }
      begin(change);
      ProcessRun current = of(workspace).get(change.state().id());
      if (current == null
          || !current.revision().equals(change.state().revision())) {
        throw RunError.conflict("A execução mudou desde a leitura");
      }
      return receipted(commit(workspace, change, context), context);
    });
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<ProcessRun> matching = matching(workspace, inState(listing),
          listing.card());
      int from = start(listing.cursor(), matching.size());
      int to = Math.min(from + listing.limit(), matching.size());
      String next = to < matching.size() ? Integer.toString(to) : null;
      return new Results(matching.subList(from, to), next);
    });
  }

  @Override
  public Uni<Results> children(WorkspaceId workspace, RunId parent,
      String cursor, int limit) {
    return Uni.createFrom().item(() -> {
      List<ProcessRun> matching = new ArrayList<>();
      for (ProcessRun run : of(workspace).values()) {
        boolean child = run.parent()
            .filter(mother -> mother.run().equals(parent)).isPresent();
        if (child) {
          matching.add(run);
        }
      }
      matching.sort(Comparator.comparing(ProcessRun::startedAt)
          .thenComparing(run -> run.id().value()));
      int from = start(cursor, matching.size());
      int to = Math.min(from + limit, matching.size());
      String next = to < matching.size() ? Integer.toString(to) : null;
      return new Results(matching.subList(from, to), next);
    });
  }

  private static Predicate<ProcessRun> inState(Listing listing) {
    if (listing.state().isEmpty()) {
      return run -> true;
    }
    return run -> run.lifecycle() == listing.state().get();
  }

  private List<ProcessRun> matching(WorkspaceId workspace,
      Predicate<ProcessRun> inState,
      Optional<CardId> card) {
    Comparator<ProcessRun> order = Comparator
        .comparing(ProcessRun::startedAt)
        .thenComparing(run -> run.id().value());
    if (card.isEmpty()) {
      order = Comparator
          .comparing((ProcessRun run) -> run.lifecycle().value())
          .thenComparing(order);
    }
    List<ProcessRun> found = new ArrayList<>();
    for (ProcessRun run : of(workspace).values()) {
      boolean ofCard = card.map(run.card()::equals).orElse(true);
      if (ofCard && inState.test(run)) {
        found.add(run);
      }
    }
    found.sort(order);
    return found;
  }

  private static int start(String cursor, int size) {
    if (cursor == null) {
      return 0;
    }
    if (!cursor.matches("\\d{1,9}") || Integer.parseInt(cursor) > size) {
      throw RunError.invalidInput("O cursor da página é inválido.");
    }
    return Integer.parseInt(cursor);
  }

  private void begin(Change<ProcessRun> change) {
    if (!Runs.hasSomethingToSave(change)) {
      throw new IllegalStateException("a mudança chegou vazia à porta");
    }
    writes++;
    interference.run();
  }

  private ProcessRun commit(WorkspaceId workspace, Change<ProcessRun> change,
      CommandContext context) {
    ProcessRun saved = revised(change.state());
    put(workspace, saved);
    facts.addAll(change.facts());
    contexts.add(context);
    return saved;
  }

  private static ProcessRun revised(ProcessRun run) {
    return new ProcessRun(run.id(), run.workspace(), run.card(), run.board(),
        run.process(), run.processName(), run.binding(), run.milestones(),
        run.trigger(), run.cardAssignee(), run.startedBy(), run.startedAt(),
        run.lifecycle(), run.activations(), run.incidents(), run.steps(),
        run.pending(), run.closing(), run.revision().next(), run.parent(),
        run.chain(), run.migratedFrom(), run.migratedTo(),
        SignalListening.of(run.listening().current()),
        MessageListening.of(run.messages().current()),
        run.correlationKeys(), run.boundaries(), run.start());
  }

  private Map<RunId, ProcessRun> of(WorkspaceId workspace) {
    return stored.computeIfAbsent(workspace, key -> new LinkedHashMap<>());
  }
}
