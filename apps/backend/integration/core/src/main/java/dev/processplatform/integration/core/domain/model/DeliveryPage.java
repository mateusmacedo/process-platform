package dev.processplatform.integration.core.domain.model;

import java.util.List;

/**
 * Uma página das entregas de uma inscrição, das mais novas. {@code nextCursor}
 * é vazio na última página.
 */
public record DeliveryPage(List<WebhookDelivery> items, String nextCursor) {

  public DeliveryPage {
    items = List.copyOf(items);
  }
}
