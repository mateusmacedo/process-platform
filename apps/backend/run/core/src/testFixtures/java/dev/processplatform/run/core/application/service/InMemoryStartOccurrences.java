package dev.processplatform.run.core.application.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.StartOccurrences;
import io.smallrye.mutiny.Uni;

/**
 * As ocorrências e as chaves reservadas em memória, com as mesmas regras da
 * tabela: a ocorrência é conferida antes das chaves, e nada fica gravado na
 * recusa.
 */
public class InMemoryStartOccurrences implements StartOccurrences {

  /** Um pedido de cartão gravado, com a correlação dele. */
  public record Requested(StartOccurrence occurrence, String correlationId) {
  }

  private final List<Requested> requested = new ArrayList<>();
  private final Map<StartKey, StartKeyHolder> held = new HashMap<>();

  @Override
  public Uni<List<RecordedStart>> causedBy(WorkspaceId workspace,
      String cause) {
    return Uni.createFrom().item(() -> knownBy(workspace, cause));
  }

  @Override
  public Uni<Recording> register(StartOccurrence occurrence,
      String correlationId, List<StartKey> keys) {
    return Uni.createFrom().item(() -> write(occurrence, correlationId, keys));
  }

  private synchronized Recording write(StartOccurrence occurrence,
      String correlationId, List<StartKey> keys) {
    Optional<RecordedStart> known = knownBy(occurrence.binding().workspace(),
        occurrence.cause()).stream()
        .filter(start -> start.occurrenceId().equals(occurrence.id()))
        .findFirst();
    if (known.isPresent()) {
      return new Recording.Known(known.get());
    }
    Optional<StartKeyHolder> holder = keys.stream().filter(held::containsKey)
        .map(held::get).findFirst();
    if (holder.isPresent()) {
      return new Recording.Held(holder.get());
    }
    keys.forEach(key -> hold(key, occurrence.run(), occurrence.at()));
    requested.add(new Requested(occurrence, correlationId));
    return new Recording.Recorded();
  }

  @Override
  public Uni<Void> release(WorkspaceId workspace, StartKeyHolder holder) {
    return Uni.createFrom().item(() -> held.remove(holder.key(), holder))
        .replaceWithVoid();
  }

  private synchronized List<RecordedStart> knownBy(WorkspaceId workspace,
      String cause) {
    return requested.stream().map(Requested::occurrence)
        .filter(start -> start.binding().workspace().equals(workspace)
            && start.cause().equals(cause))
        .map(start -> new RecordedStart(start.id(), start.run(), start.at()))
        .toList();
  }

  /** Uma chave que outra execução já reservou. */
  public void hold(StartKey key, RunId run, Instant since) {
    held.put(key, new StartKeyHolder(key, run, since));
  }

  public List<StartKeyHolder> held() {
    return List.copyOf(held.values());
  }

  /** Os pedidos de cartão, na ordem em que foram gravados. */
  public List<Requested> requested() {
    return List.copyOf(requested);
  }
}
