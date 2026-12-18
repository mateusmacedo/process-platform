package main

import "apps/backend/backoffice-bff/internal/core"

// NOTE: as operações do contrato do board (apps/backend/board/openapi/openapi.yaml),
// em /panel-api/<caminho do board>, com os mesmos nomes de parâmetro; o teste
// do contrato confere as duas listas. Uma rota nova do board só chega ao
// painel depois de entrar aqui. O registro de mudanças (`GET .../changes`) fica
// fora: o caminho é o mesmo no run e no task, e só o canal de tempo real o lê,
// direto do board.
var boardRoutePatterns = []string{
	"GET /panel-api/v1/workspaces/{workspaceId}/boards",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/archive",
	"GET /panel-api/v1/workspaces/{workspaceId}/automation-templates",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations/{automationId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations/{automationId}/executions",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations/{automationId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations/{automationId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/automations/{automationId}/test-runs",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/bindings",
	"PUT /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/bindings/{bindingKey}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/bindings/{bindingKey}",
	"GET /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/cards",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/cards",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/card-types",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/card-types/{typeId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/card-types/{typeId}",
	"PUT /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/card-types/{typeId}/fields",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/hide",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/show",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/lock",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/unlock",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/moves",
	"PUT /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/wip-limit",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/columns/{columnId}/wip-limit",
	"PUT /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/done-column",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/done-column",
	"POST /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/labels",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/labels/{labelId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/labels/{labelId}",
	"PUT /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/rules/{rule}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/boards/{boardId}/rules/{rule}",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}",
	"PATCH /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/activity",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/archive",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/restore",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/copies",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/delegations",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/moves",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/assignee",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/assignee",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/attachments",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/attachments",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/attachments/links",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/attachments/{attachmentId}",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/attachments/{attachmentId}/content",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/blockers/{blockerId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/blockers/{blockerId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/capacity-retries",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/checklist",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/checklist/{itemId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/checklist/{itemId}/check",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/checklist/{itemId}/uncheck",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/checklist/{itemId}/convert",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/comments",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/comments",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/comments/{commentId}",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/due",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/due",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/due/complete",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/due/reopen",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/labels/{labelId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/labels/{labelId}",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/parent",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/parent",
	"GET /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/relations",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/relations/{relatedCardId}",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/relations/{relatedCardId}",
	"POST /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/runs",
	"PUT /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/type",
	"DELETE /panel-api/v1/workspaces/{workspaceId}/cards/{cardId}/type",
}

// WHY: os comandos do board são granulares; o maior pedido legítimo é o anexo
// no teto de 500 KB, que chega em base64 dentro do JSON com cerca de 683 KB. O
// teto deixa folga sobre ele e impede que um pedido grande ocupe a memória da
// função; mesmo em base64, no evento da Lambda, fica abaixo dos 6 MB que ela
// recebe por invocação.
const boardMaxRequestBytes = 1 << 20

// WHY: a página de cartões é a maior resposta do board. O teto fica abaixo dos
// 6 MB que a Lambda devolve numa invocação síncrona; acima disso a resposta
// falharia na Lambda de qualquer jeito.
const boardMaxReplyBytes = 5 << 20

func boardRelay(sessions *core.Sessions, sessionCookies cookies, client relayer) relayRoutes {
	return relayRoutes{
		prefix:          panelAPIPrefix,
		patterns:        boardRoutePatterns,
		maxRequestBytes: boardMaxRequestBytes,
		unavailable: unavailableReply{
			code:     "board_unavailable",
			message:  "Não foi possível falar com o serviço de quadros agora",
			logEvent: "board_relay_failed",
		},
		sessions: sessions,
		cookies:  sessionCookies,
		relay:    client,
	}
}
