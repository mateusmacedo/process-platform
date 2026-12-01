package main

import "apps/services/backoffice-bff/internal/core"

// NOTE: o painel chama o access pela própria origem, em /access/<caminho do
// access>.
var accessRoutePatterns = []string{
	"GET /access/permissions",
	"GET /access/people",
	"GET /access/workspaces",
	"POST /access/workspaces",
	"GET /access/workspaces/{id}",
	"POST /access/workspaces/{id}/roles",
	"PUT /access/workspaces/{id}/roles/{roleId}",
	"PUT /access/workspaces/{id}/members/{personId}",
	"DELETE /access/workspaces/{id}/members/{personId}",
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
