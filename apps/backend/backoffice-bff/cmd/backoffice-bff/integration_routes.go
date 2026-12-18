package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as operações de webhooks e de integrações de entrada do integration, com os mesmos nomes de parâmetro.
var integrationRoutePatterns = []string{
	"GET /panel-api/v1/workspaces/{workspaceId}/webhooks",
	"POST /panel-api/v1/workspaces/{workspaceId}/webhooks",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/webhooks/{webhookId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/webhooks/{webhookId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/webhooks/{webhookId}/deliveries",
	"POST /panel-api/v1/workspaces/{workspaceId}/webhooks/{webhookId}/deliveries/{deliveryId}/redeliveries",
	"GET /panel-api/v1/workspaces/{workspaceId}/inbound-integrations",
	"POST /panel-api/v1/workspaces/{workspaceId}/inbound-integrations",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/receptions",
}

// WHY: mesmo teto dos outros serviços; fica abaixo do limite de 6 MB da Lambda.
const integrationMaxRequestBytes = 1 << 20

// WHY: a criação devolve o segredo de assinatura, e a resposta fica abaixo do
// limite de 6 MB da Lambda.
const integrationMaxReplyBytes = 5 << 20

// WHY: o relay não registra corpo de resposta; o segredo da criação não chega a log.
func integrationRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        integrationRoutePatterns,
		maxRequestBytes: integrationMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "integration_unavailable",
			message:  "Não foi possível falar com o serviço de integrações agora",
			logEvent: "integration_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
