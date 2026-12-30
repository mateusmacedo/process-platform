package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as operações do contrato do process (apps/backend/process/openapi/openapi.yaml),
// em /panel-api/<caminho do process>, com os mesmos nomes de parâmetro; o teste
// do contrato confere se a lista cobre as operações dele. Uma rota nova do
// process só chega ao painel depois de entrar aqui.
var processRoutePatterns = []string{
	"GET /panel-api/v1/workspaces/{workspaceId}/node-types",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/processes/{processId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/archive",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/restore",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/duplicates",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft",
	"PUT /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions/{number}",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions/{number}/restore",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets/{sampleSetId}",
	"PUT /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets/{sampleSetId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/sample-sets/{sampleSetId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/validations",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/contract-readings",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/simulations",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/comparisons",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/versions",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/versions",
	"GET /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/versions/{number}",
	"POST /panel-api/v1/workspaces/{workspaceId}/processes/{processId}/versions/{number}/deactivation",
	"GET /panel-api/v1/workspaces/{workspaceId}/activity-types",
	"POST /panel-api/v1/workspaces/{workspaceId}/schema-conversions",
	"GET /panel-api/v1/workspaces/{workspaceId}/connections",
	"POST /panel-api/v1/workspaces/{workspaceId}/connections",
	"GET /panel-api/v1/workspaces/{workspaceId}/connections/{connectionId}",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/connections/{connectionId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/connections/{connectionId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/partners",
	"POST /panel-api/v1/workspaces/{workspaceId}/partners",
	"GET /panel-api/v1/workspaces/{workspaceId}/partners/{partnerId}",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/partners/{partnerId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/partners/{partnerId}",
}

// WHY: a gravação do rascunho, a validação e a simulação levam o grafo inteiro
// no corpo. O teto fica acima do que o access e o board aceitam e abaixo dos
// 6 MB que a Lambda recebe por invocação; um grafo maior que isso falharia na
// Lambda de qualquer jeito.
const processMaxRequestBytes = 5 << 20

// WHY: o rascunho e a versão publicada voltam com o grafo inteiro. O teto fica
// abaixo dos 6 MB que a Lambda devolve numa invocação síncrona; acima disso a
// resposta falharia na Lambda de qualquer jeito.
const processMaxReplyBytes = 5 << 20

func processRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        processRoutePatterns,
		maxRequestBytes: processMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "process_unavailable",
			message:  "Não foi possível falar com o serviço de processos agora",
			logEvent: "process_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
