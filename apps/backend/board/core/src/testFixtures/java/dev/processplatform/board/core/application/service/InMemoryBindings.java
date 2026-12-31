package dev.processplatform.board.core.application.service;

import dev.processplatform.board.core.domain.model.Revision;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.application.service.WriteRecorder.Effect;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Change;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventStartClaim;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Bindings;
import io.smallrye.mutiny.Uni;

/**
 * Segue o contrato da porta: a versão nova só entra sobre a versão de cabeça
 * que a ativação ou a remoção leu, cada versão fica guardada, e a leitura dos
 * vínculos em uso não emite a versão inativa.
 */
public class InMemoryBindings implements Bindings {

  private final Map<String, BoardBindingVersion> current = new LinkedHashMap<>();
  private final List<BoardBindingVersion> versions = new ArrayList<>();
  private final Map<String, BoardBindingVersion> byVersion = new LinkedHashMap<>();
  private final WriteRecorder recorder;
  private Runnable interference = () -> {
  };

  public InMemoryBindings(WriteRecorder recorder) {
    this.recorder = recorder;
  }

  public void clear() {
    current.clear();
    versions.clear();
    byVersion.clear();
  }

  /** Outro pedido que grava logo antes de cada ativação. */
  public void interfere(Runnable change) {
    interference = change;
  }

  /** Guarda a versão como a em uso do vínculo, sem fatos nem recibo. */
  public void put(WorkspaceId workspace, BoardBindingVersion binding) {
    current.put(key(workspace, binding), binding);
    versions.add(binding);
    byVersion.put(key(workspace, binding) + "#" + binding.version(), binding);
  }

  /** Todas as versões gravadas, na ordem em que entraram. */
  public List<BoardBindingVersion> versions() {
    return List.copyOf(versions);
  }

  @Override
  public Uni<List<BoardBindingVersion>> current(WorkspaceId workspace,
      BoardId board) {
    return Uni.createFrom().item(() -> {
      List<BoardBindingVersion> found = new ArrayList<>();
      String prefix = workspace.value() + "/" + board.value() + "/";
      for (Map.Entry<String, BoardBindingVersion> entry : current
          .entrySet()) {
        if (entry.getKey().startsWith(prefix) && entry.getValue().active()) {
          found.add(entry.getValue());
        }
      }
      return found;
    });
  }

  @Override
  public Uni<BoardBindingVersion> version(WorkspaceId workspace, BoardId board,
      BindingKey key, int version) {
    return Uni.createFrom().item(() -> byVersion.get(workspace.value() + "/"
        + board.value() + "/" + key.value() + "#" + version));
  }

  @Override
  public Uni<BoardBindingVersion> head(WorkspaceId workspace, BoardId board,
      BindingKey key) {
    return Uni.createFrom().item(() -> current.get(workspace.value() + "/"
        + board.value() + "/" + key.value()));
  }

  @Override
  public Uni<List<EventStartClaim>> owners(WorkspaceId workspace,
      List<EventStartClaim> wanted) {
    return Uni.createFrom().item(() -> ownersOf(workspace, wanted));
  }

  @Override
  public Uni<Revision> generation(WorkspaceId workspace, BoardId board) {
    return Uni.createFrom().item(() -> new Revision(versions.size()));
  }

  @Override
  public Uni<BoardBindingVersion> activate(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, EventStartClaim.Changes claims,
      CommandContext context) {
    return written(workspace, activation, claims, context);
  }

  @Override
  public Uni<BoardBindingVersion> remove(WorkspaceId workspace,
      Change<BoardBindingVersion> removal, EventStartClaim.Changes claims,
      CommandContext context) {
    return written(workspace, removal, claims, context);
  }

  /** As reservas saem dos vínculos em uso, como a gravação as mantém. */
  private List<EventStartClaim> ownersOf(WorkspaceId workspace,
      List<EventStartClaim> wanted) {
    List<EventStartClaim> owners = new ArrayList<>();
    for (Map.Entry<String, BoardBindingVersion> entry : current.entrySet()) {
      if (!entry.getKey().startsWith(workspace.value() + "/")) {
        continue;
      }
      for (EventStartClaim held : entry.getValue().claims()) {
        if (wanted.stream().anyMatch(held::isAbout)) {
          owners.add(held);
        }
      }
    }
    return owners;
  }

  private Uni<BoardBindingVersion> written(WorkspaceId workspace,
      Change<BoardBindingVersion> activation, EventStartClaim.Changes claims,
      CommandContext context) {
    return Uni.createFrom().item(() -> {
      interference.run();
      BoardBindingVersion binding = activation.state();
      BoardBindingVersion stored = current.get(key(workspace, binding));
      int inUse = stored == null ? 0 : stored.version();
      if (inUse != binding.version() - 1) {
        throw BoardError.preconditionFailed("O vínculo mudou desde a leitura");
      }
      if (!claims.held()
          .containsAll(ownersOf(workspace, claims.held()))) {
        throw BoardError.preconditionFailed("Outro vínculo reservou antes");
      }
      put(workspace, binding);
      recorder.commit(workspace, context, Effect.CHANGED, binding,
          activation.facts());
      return binding;
    });
  }

  private static String key(WorkspaceId workspace,
      BoardBindingVersion binding) {
    return workspace.value() + "/" + binding.board().value() + "/"
        + binding.key().value();
  }
}
