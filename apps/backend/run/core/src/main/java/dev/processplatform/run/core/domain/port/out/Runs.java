package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Change;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * A projeção das execuções, que a API lê e o workflow mantém (ADR 0040).
 *
 * <p>
 * NOTE: {@code find} emite a execução do workspace, com leitura forte, ou
 * {@code null} quando ela não existe. As escritas recebem a mudança com os
 * fatos e o contexto, e gravam numa só transação a execução, um item de
 * outbox e um registro da linha do tempo por fato e a chave do contexto
 * (ADR 0032); a mudança nunca chega sem nada a gravar
 * ({@link #hasSomethingToSave}). {@code create} e {@code save}
 * emitem a execução com a revisão nova; {@code create} falha com
 * {@code conflict} quando a execução já existe, e {@code save} quando a
 * revisão do estado da mudança já não é a gravada; as duas falham com
 * {@code idempotency_key_reused} quando a chave do contexto já gravou um
 * pedido diferente. {@code list} emite as execuções do workspace, num ciclo de
 * vida ou em todos, ordenadas pelo ciclo de vida e, dentro dele, da iniciada
 * há mais tempo para a mais nova, ou as de um cartão, da mais antiga para a
 * mais nova, até {@code limit} por página; o cursor da página seguinte é
 * {@code null} na última, e um cursor que ela não emitiu é entrada inválida.
 * A lista é eventual: a execução gravada agora pode demorar a aparecer.
 * {@code children} emite as execuções filhas de uma execução (ADR 0043), da
 * iniciada há mais tempo para a mais nova, nas mesmas páginas, com leitura
 * forte.
 */
public interface Runs {

  /**
   * Os fatos da mudança ou, sem eles, a escuta de sinais ou a espera de
   * mensagens que mudou.
   *
   * <p>
   * WHY: escutar um sinal ou esperar uma mensagem numa borda não é um fato da
   * execução, mas a inscrição precisa estar gravada quando eles chegarem.
   */
  static boolean hasSomethingToSave(Change<ProcessRun> change) {
    ProcessRun run = change.state();
    return !change.isEmpty() || run.listening().changed()
        || run.messages().changed();
  }

  Uni<ProcessRun> find(WorkspaceId workspace, RunId id);

  Uni<ProcessRun> create(WorkspaceId workspace, Change<ProcessRun> creation,
      CommandContext context);

  Uni<ProcessRun> save(WorkspaceId workspace, Change<ProcessRun> change,
      CommandContext context);

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  Uni<Results> children(WorkspaceId workspace, RunId parent, String cursor,
      int limit);

  /**
   * NOTE: sem {@code state}, todos os ciclos de vida; sem {@code card}, o
   * workspace inteiro; {@code cursor} é {@code null} na primeira página. As
   * execuções do cartão não se filtram pelo ciclo de vida.
   */
  record Listing(Optional<Lifecycle> state, Optional<CardId> card,
      String cursor, int limit) {

    public Listing {
      Objects.requireNonNull(state, "state");
      Objects.requireNonNull(card, "card");
      if (state.isPresent() && card.isPresent()) {
        throw new IllegalArgumentException(
            "a lista do cartão não se filtra pelo ciclo de vida");
      }
    }
  }

  record Results(List<ProcessRun> runs, String nextCursor) {

    public Results {
      runs = List.copyOf(runs);
    }
  }
}
