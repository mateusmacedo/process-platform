package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as rotas das definições de processo do contrato da API do painel
// (apps/frontend/backoffice-mock/openapi.yaml), em /panel-api/<caminho da API>.
// As de quadros vão para o board; as administrativas do mock e o /health dele
// ficam de fora.
var panelAPIRoutePatterns = []string{
	"GET /panel-api/process-definitions",
	"POST /panel-api/process-definitions",
	"GET /panel-api/process-definitions/{id}",
	"PUT /panel-api/process-definitions/{id}",
}

const panelAPIPrefix = "/panel-api"

// WHY: a gravação leva o documento inteiro da definição de processo. O teto é
// o mesmo da resposta, para a definição que o painel lê poder ser gravada de
// volta, e fica abaixo dos 6 MB que a Lambda recebe por invocação.
const panelAPIMaxRequestBytes = 5 << 20

// WHY: a lista de definições pode trazer o documento inteiro de cada uma. O
// teto fica abaixo dos 6 MB que a Lambda devolve numa invocação síncrona;
// acima disso a resposta falharia na Lambda de qualquer jeito.
const panelAPIMaxReplyBytes = 5 << 20

func panelAPIRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        panelAPIRoutePatterns,
		maxRequestBytes: panelAPIMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "panel_api_unavailable",
			message:  "Não foi possível falar com a API do painel agora",
			logEvent: "panel_api_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
