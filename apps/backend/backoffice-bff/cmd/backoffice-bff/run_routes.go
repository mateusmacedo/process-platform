package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as operações do run (apps/backend/run/openapi/openapi.yaml), com os
// mesmos nomes de parâmetro; o teste do contrato confere as duas listas. O
// `GET .../cards/{cardId}/runs` é do run, e o `POST` do mesmo caminho é do
// board: o ServeMux separa os dois pelo método. As outras rotas de
// `.../boards/{boardId}` são do board, e o ServeMux fica com a mais específica.
// O registro de mudanças (`GET .../changes`) fica fora: o caminho é o mesmo no
// board e no task, e só o canal de tempo real o lê, direto do run.
var runRoutePatterns = []string{
	"GET /panel-api/v1/workspaces/{workspaceId}/runs",
	"GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/timeline",
	"GET /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/children",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/cancellations",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/pauses",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/resumptions",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/signals",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/messages",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/ad-hoc-activities",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/ad-hoc-activities/{activationId}/cancellations",
	"POST /panel-api/v1/workspaces/{workspaceId}/runs/{runId}/incidents/{incidentId}/resolutions",
	"GET /panel-api/v1/workspaces/{workspaceId}/incidents",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/start-subscriptions",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/runs",
	"POST /panel-api/v1/workspaces/{workspaceId}/migration-plans",
	"GET /panel-api/v1/workspaces/{workspaceId}/migration-plans/{planId}",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/migration-plans/{planId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/migration-plans/{planId}/analyses",
	"GET /panel-api/v1/workspaces/{workspaceId}/migration-plans/{planId}/analyses/{analysisId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/migration-plans/{planId}/batches",
	"GET /panel-api/v1/workspaces/{workspaceId}/migration-batches/{batchId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/migration-batches/{batchId}/cancellations",
}

// WHY: o teto impede que um pedido grande ocupe a memória da função e fica
// abaixo dos 6 MB que a Lambda recebe por invocação.
const runMaxRequestBytes = 1 << 20

// WHY: a execução volta com as ativações em curso e o resultado. O teto fica
// abaixo dos 6 MB que a Lambda devolve numa invocação síncrona; acima disso a
// resposta falharia na Lambda de qualquer jeito.
const runMaxReplyBytes = 5 << 20

func runRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        runRoutePatterns,
		maxRequestBytes: runMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "run_unavailable",
			message:  "Não foi possível falar com o serviço de execuções agora",
			logEvent: "run_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
