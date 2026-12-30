package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as operações do contrato do assistance (apps/backend/assistance/openapi/openapi.yaml),
// em /panel-api/<caminho do assistance>, com os mesmos nomes de parâmetro; o
// teste do contrato confere se a lista cobre as operações dele. O registro de
// mudanças (`GET .../changes`) fica fora: o caminho é o mesmo nos outros donos,
// e o painel o recebe pelo canal de tempo real.
var assistanceRoutePatterns = []string{
	"GET /panel-api/v1/workspaces/{workspaceId}/assistance/settings",
	"PUT /panel-api/v1/workspaces/{workspaceId}/assistance/settings",
	"GET /panel-api/v1/workspaces/{workspaceId}/assistance/suggestions",
	"POST /panel-api/v1/workspaces/{workspaceId}/assistance/suggestions",
	"GET /panel-api/v1/workspaces/{workspaceId}/assistance/suggestions/{suggestionId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/assistance/suggestions/{suggestionId}/cancel",
	"POST /panel-api/v1/workspaces/{workspaceId}/assistance/suggestions/{suggestionId}/stop",
}

// WHY: o pedido leva o texto da pessoa e a seleção, e não o grafo, que o
// assistance lê do serviço dono.
const assistanceMaxRequestBytes = 1 << 20

// WHY: a sugestão volta com todas as partes; o teto fica abaixo dos 6 MB que a
// Lambda devolve numa invocação síncrona.
const assistanceMaxReplyBytes = 5 << 20

func assistanceRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        assistanceRoutePatterns,
		maxRequestBytes: assistanceMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "assistance_unavailable",
			message:  "Não foi possível falar com a operação assistida agora",
			logEvent: "assistance_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
