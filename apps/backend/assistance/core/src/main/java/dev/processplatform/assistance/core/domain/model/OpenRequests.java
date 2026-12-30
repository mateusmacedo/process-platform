package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Os pedidos abertos de uma pessoa num espaço, cada um com o prazo dele. O
 * vencido não conta, e {@code version} decide a corrida entre duas gravações.
 */
public record OpenRequests(Map<SuggestionId, Instant> deadlines, long version) {

  public static final int LIMIT = 3;

  public OpenRequests {
    deadlines = Map.copyOf(deadlines);
  }

  public static OpenRequests none() {
    return new OpenRequests(Map.of(), 0);
  }

  /**
   * Com a vaga do pedido; o próprio registro quando ele já a tem, e vazio
   * quando não sobra vaga.
   */
  public Optional<OpenRequests> reserving(SuggestionId id, Instant deadline,
      Instant now) {
    Map<SuggestionId, Instant> open = openAt(now);
    if (open.containsKey(id)) {
      return Optional.of(this);
    }
    if (open.size() >= LIMIT) {
      return Optional.empty();
    }
    open.put(id, deadline);
    return Optional.of(new OpenRequests(open, version + 1));
  }

  /** Sem a vaga do pedido; o próprio registro quando ele não a tinha. */
  public OpenRequests releasing(SuggestionId id, Instant now) {
    if (!deadlines.containsKey(id)) {
      return this;
    }
    Map<SuggestionId, Instant> open = openAt(now);
    open.remove(id);
    return new OpenRequests(open, version + 1);
  }

  private Map<SuggestionId, Instant> openAt(Instant now) {
    Map<SuggestionId, Instant> open = new LinkedHashMap<>(deadlines);
    open.values().removeIf(deadline -> !deadline.isAfter(now));
    return open;
  }
}
