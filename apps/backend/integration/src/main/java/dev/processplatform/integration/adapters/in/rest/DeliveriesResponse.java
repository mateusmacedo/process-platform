package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Uma página das entregas, das mais novas. {@code nextCursor} vem nulo na
 * última
 * página; com ele, a próxima página sai com {@code ?cursor=}.
 */
public record DeliveriesResponse(List<DeliveryResponse> items,
    @Schema(nullable = true) String nextCursor) {
}
