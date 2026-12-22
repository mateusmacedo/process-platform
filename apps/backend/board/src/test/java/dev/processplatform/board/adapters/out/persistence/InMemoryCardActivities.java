package dev.processplatform.board.adapters.out.persistence;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.CardActivity;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.CardActivities;
import io.quarkus.test.Mock;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Segue o contrato da porta (do registro mais recente ao mais antigo, o mesmo
 * instante pelo {@code eventId}, do maior ao menor); a leitura de verdade é
 * testada no adaptador do DynamoDB e contra o Floci.
 */
@Mock
@ApplicationScoped
public class InMemoryCardActivities implements CardActivities {

  private static final Comparator<CardActivity> MOST_RECENT_FIRST = Comparator
      .comparing(CardActivity::occurredAt)
      .thenComparing(CardActivity::eventId).reversed();

  private final Map<String, List<CardActivity>> stored = new ConcurrentHashMap<>();

  public void clear() {
    stored.clear();
  }

  public void add(WorkspaceId workspace, CardId card,
      CardActivity activity) {
    stored.computeIfAbsent(key(workspace, card),
        unused -> new CopyOnWriteArrayList<>()).add(activity);
  }

  @Override
  public Uni<Results> list(WorkspaceId workspace, Listing listing) {
    return Uni.createFrom().item(() -> {
      List<CardActivity> ordered = new ArrayList<>(
          stored.getOrDefault(key(workspace, listing.card()), List.of()));
      ordered.sort(MOST_RECENT_FIRST);
      int start = listing.cursor() == null
          ? 0
          : positionAfter(ordered, listing.cursor());
      int end = Math.min(start + listing.limit(), ordered.size());
      String next = end < ordered.size()
          ? ordered.get(end - 1).eventId()
          : null;
      return new Results(ordered.subList(start, end), next);
    });
  }

  private static int positionAfter(List<CardActivity> ordered,
      String cursor) {
    for (int index = 0; index < ordered.size(); index++) {
      if (ordered.get(index).eventId().equals(cursor)) {
        return index + 1;
      }
    }
    throw BoardError.invalidInput("Cursor do histórico do cartão inválido");
  }

  private static String key(WorkspaceId workspace, CardId card) {
    return workspace.value() + "/" + card.value();
  }
}
