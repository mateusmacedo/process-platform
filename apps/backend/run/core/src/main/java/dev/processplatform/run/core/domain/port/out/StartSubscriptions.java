package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.LastStart;
import dev.processplatform.run.core.domain.model.StartBinding;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Os vínculos por evento e os Inícios que cada um inscreveu. */
public interface StartSubscriptions {

  /**
   * O vínculo como está gravado: a versão dele, zero quando nunca foi gravado,
   * e os Inícios inscritos, vazios no removido e no que não é por evento.
   */
  record Stored(int version, Optional<StartBinding> active) {

    public Stored {
      Objects.requireNonNull(active, "active");
    }

    public static Stored nothing() {
      return new Stored(0, Optional.empty());
    }
  }

  Uni<Stored> of(WorkspaceId workspace, BoardId board, String bindingKey);

  /** Os vínculos por evento ativos do workspace, com leitura forte. */
  Uni<List<StartBinding>> activeIn(WorkspaceId workspace);

  /**
   * Grava o vínculo no lugar da versão anterior ou dele mesmo. Emite falso, sem
   * gravar, quando há uma versão mais nova.
   */
  Uni<Boolean> activate(StartBinding binding);

  /**
   * Tira as inscrições do vínculo e guarda a versão, para a ativação anterior
   * que chegar depois não as repor. Emite falso, sem gravar, quando há uma
   * versão mais nova.
   */
  Uni<Boolean> retire(WorkspaceId workspace, BoardId board,
      BindingRef binding);

  /** Guarda a última ocorrência do Início; a mais antiga não troca a nova. */
  Uni<Void> occurred(WorkspaceId workspace, LastStart last);

  Uni<List<LastStart>> lastIn(WorkspaceId workspace, BoardId board);
}
