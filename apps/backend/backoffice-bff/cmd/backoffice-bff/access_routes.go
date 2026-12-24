package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: o painel chama o access pela própria origem, em /access/<caminho do
// access>. As rotas do diretório escrevem {workspaceId}, o nome que a linha do
// pedido procura; as anteriores a ele ficam com {id}.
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
	"POST /access/workspaces/{workspaceId}/groups",
	"PUT /access/workspaces/{workspaceId}/groups/{groupId}",
	"DELETE /access/workspaces/{workspaceId}/groups/{groupId}",
	"PUT /access/workspaces/{workspaceId}/members/{personId}/attributes",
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
