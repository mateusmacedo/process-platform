package dev.processplatform.run.worker.adapters.in.queue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import io.quarkus.arc.All;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * As rotas da fila de entrada, por tipo; dois beans para o mesmo tipo falham.
 */
@ApplicationScoped
public class InboxRoutes {

  private final Map<String, InboxRoute> byType = new HashMap<>();

  public InboxRoutes(@All List<InboxRoute> routes) {
    for (InboxRoute route : routes) {
      InboxRoute previous = byType.putIfAbsent(route.type(), route);
      if (previous != null) {
        throw new IllegalStateException(
            "Duas rotas para o tipo " + route.type());
      }
    }
  }

  public Optional<InboxRoute> find(String type) {
    return Optional.ofNullable(byType.get(type));
  }

  public int size() {
    return byType.size();
  }
}
