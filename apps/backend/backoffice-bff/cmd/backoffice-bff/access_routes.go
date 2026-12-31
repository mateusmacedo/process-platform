package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: o painel chama o access pela própria origem, em /access/<caminho do
// access>. O espaço do caminho se chama {workspaceId}, o nome que a linha do
// pedido procura; no contrato do access ele é {id}.
var accessRoutePatterns = []string{
	"GET /access/me",
	"PUT /access/me/recent-workspaces/{workspaceId}",
	"GET /access/permissions",
	"GET /access/people",
	"POST /access/people",
	"POST /access/people/{personId}/deactivation",
	"POST /access/people/{personId}/reactivation",
	"GET /access/platform-admins",
	"PUT /access/platform-admins/{personId}",
	"DELETE /access/platform-admins/{personId}",
	"GET /access/workspaces",
	"POST /access/workspaces",
	"GET /access/workspaces/{workspaceId}",
	"PATCH /access/workspaces/{workspaceId}",
	"DELETE /access/workspaces/{workspaceId}",
	"POST /access/workspaces/{workspaceId}/roles",
	"PUT /access/workspaces/{workspaceId}/roles/{roleId}",
	"DELETE /access/workspaces/{workspaceId}/roles/{roleId}",
	"PUT /access/workspaces/{workspaceId}/members/{personId}",
	"DELETE /access/workspaces/{workspaceId}/members/{personId}",
	"POST /access/workspaces/{workspaceId}/invitations",
	"POST /access/workspaces/{workspaceId}/groups",
	"PUT /access/workspaces/{workspaceId}/groups/{groupId}",
	"DELETE /access/workspaces/{workspaceId}/groups/{groupId}",
	"PUT /access/workspaces/{workspaceId}/members/{personId}/attributes",
	"GET /access/agent-profiles",
	"GET /access/workspaces/{workspaceId}/agents",
	"POST /access/workspaces/{workspaceId}/agents",
	"GET /access/workspaces/{workspaceId}/agents/{agentId}",
	"PUT /access/workspaces/{workspaceId}/agents/{agentId}",
	"GET /access/workspaces/{workspaceId}/agent-operators",
	"PUT /access/workspaces/{workspaceId}/agent-operators",
}

const accessPrefix = "/access"

// WHY: o corpo vai para outro serviço; o teto impede que um pedido grande
// ocupe a memória da função.
const accessMaxRequestBytes = 64 << 10

// WHY: o espaço volta com os membros, os atributos e o diretório inteiro numa
// resposta só. O teto fica abaixo dos 6 MB que a Lambda devolve numa invocação
// síncrona; acima disso a resposta falharia na Lambda de qualquer jeito.
const accessMaxReplyBytes = 5 << 20

func accessRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          accessPrefix,
		patterns:        accessRoutePatterns,
		maxRequestBytes: accessMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "access_unavailable",
			message:  "Não foi possível falar com o serviço de acesso agora",
			logEvent: "access_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
