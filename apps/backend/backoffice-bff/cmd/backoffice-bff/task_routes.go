package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as operações do task (apps/backend/task/openapi/openapi.yaml), com os
// mesmos nomes de parâmetro; o teste do contrato confere as duas listas. O
// `taskId` tem a forma `<runId>.<activationId>`, com ponto: o curinga do
// ServeMux casa o segmento inteiro. A caixa da pessoa fica sob `me`, um
// segmento literal que nenhum outro serviço usa depois do workspace.
var taskRoutePatterns = []string{
	"GET /panel-api/v1/workspaces/{workspaceId}/me/tasks",
	"GET /panel-api/v1/workspaces/{workspaceId}/tasks",
	"GET /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/assignments",
	"POST /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/claims",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/claims/current",
	"POST /panel-api/v1/workspaces/{workspaceId}/tasks/{taskId}/decisions",
}

// WHY: o teto impede que um pedido grande ocupe a memória da função e fica
// abaixo dos 6 MB que a Lambda recebe por invocação.
const taskMaxRequestBytes = 1 << 20

// WHY: o teto fica abaixo dos 6 MB que a Lambda devolve numa invocação
// síncrona; acima disso a resposta falharia na Lambda de qualquer jeito.
const taskMaxReplyBytes = 5 << 20

func taskRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        taskRoutePatterns,
		maxRequestBytes: taskMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "task_unavailable",
			message:  "Não foi possível falar com o serviço de tarefas agora",
			logEvent: "task_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
