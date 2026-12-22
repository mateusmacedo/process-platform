package dev.processplatform.integration.adapters.in.rest;

import java.util.List;

/** As integrações de entrada do workspace, sem segredo. */
public record InboundIntegrationsResponse(
    List<InboundIntegrationResponse> items) {
}
