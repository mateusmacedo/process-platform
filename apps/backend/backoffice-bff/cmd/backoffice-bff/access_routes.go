package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: o painel chama o access pela própria origem, em /access/<caminho do
// access>.
var accessRoutePatterns = []string{
	"GET /access/me",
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
	"GET /access/workspaces/{id}",
	"PATCH /access/workspaces/{id}",
	"DELETE /access/workspaces/{id}",
	"POST /access/workspaces/{id}/roles",
	"PUT /access/workspaces/{id}/roles/{roleId}",
	"DELETE /access/workspaces/{id}/roles/{roleId}",
	"PUT /access/workspaces/{id}/members/{personId}",
	"DELETE /access/workspaces/{id}/members/{personId}",
	"POST /access/workspaces/{id}/invitations",
}

const accessPrefix = "/access"

// WHY: o corpo vai para outro serviço; o teto impede que um pedido grande
// ocupe a memória da função.
const accessMaxRequestBytes = 64 << 10

// WHY: a resposta vem de outro serviço; o teto impede que um corpo fora do
// esperado ocupe a memória da função.
const accessMaxReplyBytes = 1 << 20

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
