package dev.processplatform.integration.core.domain.model;

import java.util.List;

/**
 * Uma página de recepções, da mais recente para a mais antiga. O cursor vem
 * nulo
 * na última página.
 */
public record ReceptionPage(List<InboundReception> items, String nextCursor) {

  public ReceptionPage {
    items = List.copyOf(items);
  }
}
