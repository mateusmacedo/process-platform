package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

/** As inscrições do workspace, sem segredo. */
public record WebhooksResponse(List<WebhookResponse> items) {
}
