package main

import (
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"

	"apps/backend/backoffice-bff/internal/relay"
)

const accessContractPath = "../../../access/openapi/openapi.yaml"

// WHY: a consulta de um membro é dos serviços de domínio, com o token de quem
// age; o painel lê os membros nos detalhes do espaço.
const memberQueryShape = "GET /workspaces/{}/members/{}"

// WHY: quem resolve as referências do diretório é o run, com o token de
// máquina dele; a sessão do painel não tem esse escopo.
const directoryResolutionShape = "POST /workspaces/{}/directory-resolutions"

// WHY: a situação do espaço é lida pelos serviços, com o token de máquina
// deles; a sessão do painel não tem esse escopo.
const workspaceStatusShape = "GET /workspaces/{}/status"

// WHY: as permissões de outra pessoa são lidas pelo assistance, com o token de
// máquina dele; a sessão do painel não tem esse escopo.
const memberPermissionsShape = "GET /workspaces/{}/members/{}/permissions"

var directoryRoutePatterns = []string{
	"POST /access/workspaces/{workspaceId}/groups",
	"PUT /access/workspaces/{workspaceId}/groups/{groupId}",
	"DELETE /access/workspaces/{workspaceId}/groups/{groupId}",
	"PUT /access/workspaces/{workspaceId}/members/{personId}/attributes",
}

// routeShapes tira o prefixo do BFF e o nome dos parâmetros.
//
// WHY: o access chama de {id} o espaço em todas as rotas, e o BFF escreve
// {workspaceId}; o que precisa bater é o método e a forma do caminho.
func routeShapes(operations []string, prefix string) []string {
	shapes := make([]string, 0, len(operations))
	for _, operation := range operations {
		withoutPrefix := strings.Replace(operation, " "+prefix+"/", " /", 1)
		shapes = append(shapes, routeParameter.ReplaceAllString(withoutPrefix, "{}"))
	}
	return shapes
}

func TestAccessRoutesSeguemOContratoDoAccess(t *testing.T) {
	operations := routeShapes(contractOperations(t, accessContractPath), panelAPIPrefix)
	contract := relayedOperations(t, operations, memberQueryShape, directoryResolutionShape,
		workspaceStatusShape, memberPermissionsShape)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do access: o formato do arquivo mudou")
	}
	patterns := routeShapes(accessRoutePatterns, accessPrefix)

	for _, operation := range contract {
		if !slices.Contains(patterns, operation) {
			t.Errorf("a operação %q do contrato do access não está na lista do BFF", operation)
		}
	}
	for _, pattern := range patterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota %q da lista do BFF não está no contrato do access", pattern)
		}
	}
}

func TestAccessRoutesRepassamODiretorioDoEspacoComOBearer(t *testing.T) {
	for _, pattern := range directoryRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK, Header: jsonHeader(), Body: []byte(`{"id":"g-1"}`)}}
			request := httptest.NewRequest(method, path, strings.NewReader(`{"name":"Fiscal","members":[]}`))

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			body, _ := io.ReadAll(response.Body)
			if response.StatusCode != http.StatusOK || string(body) != `{"id":"g-1"}` {
				t.Fatalf("resposta inesperada: %d %s", response.StatusCode, body)
			}
			if len(service.calls) != 1 {
				t.Fatalf("esperava uma chamada ao access, feitas %d", len(service.calls))
			}
			call := service.calls[0]
			if call.Method != method || call.Path != strings.TrimPrefix(path, accessPrefix) ||
				string(call.Body) != `{"name":"Fiscal","members":[]}` || service.tokens[0] != "token-da-ana" {
				t.Fatalf("chamada inesperada: %+v com %v", call, service.tokens)
			}
		})
	}
}

func TestAccessRoutesRepassamOsErrosDoDiretorioComoVieram(t *testing.T) {
	cases := map[string]int{
		"group_name_taken": http.StatusConflict,
		"conflict":         http.StatusConflict,
		"invalid_input":    http.StatusBadRequest,
		"forbidden":        http.StatusForbidden,
		"not_found":        http.StatusNotFound,
	}
	for code, status := range cases {
		t.Run(code, func(t *testing.T) {
			service := &stubRelay{reply: relay.Reply{Status: status, Header: jsonHeader(), Body: []byte(`{"error":{"code":"` + code + `"}}`)}}
			request := httptest.NewRequest(http.MethodPost, "/access/workspaces/w-1/groups", strings.NewReader(`{}`))

			response := relayThrough(service, &stubProvider{}, writingFromPanel(request))

			if response.StatusCode != status || errorCode(t, response) != code {
				t.Fatalf("esperava %d %s do access, recebido %d", status, code, response.StatusCode)
			}
		})
	}
}

func TestAccessRoutesRecusamMudarODiretorioVindoDeOutroSite(t *testing.T) {
	for _, pattern := range directoryRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}
			request := signedIn(httptest.NewRequest(method, path, strings.NewReader(`{}`)))
			request.Header.Set("Origin", "https://outro.example")

			response := relayThrough(service, &stubProvider{}, request)

			if response.StatusCode != http.StatusForbidden || len(service.calls) != 0 {
				t.Fatalf("esperava 403 sem chegar ao access: %d, chamadas %d", response.StatusCode, len(service.calls))
			}
		})
	}
}

func TestAccessRoutesDoDiretorioLevamOEspacoNaLinhaDoPedido(t *testing.T) {
	for _, pattern := range directoryRoutePatterns {
		t.Run(pattern, func(t *testing.T) {
			output := captureLogs(t, "info")
			method, path := samplePath(pattern)
			service := &stubRelay{reply: relay.Reply{Status: http.StatusOK}}

			relayThrough(service, &stubProvider{}, writingFromPanel(httptest.NewRequest(method, path, strings.NewReader(`{}`))))

			summary := requestSummary(t, output)
			if summary["route"] != pattern || summary["workspaceId"] != "workspaceId-1" {
				t.Fatalf("a linha do pedido deveria levar a rota e o espaço: %v", summary)
			}
			if strings.Contains(output.String(), "personId-1") {
				t.Fatalf("a linha do pedido não leva a pessoa do caminho: %s", output.String())
			}
		})
	}
}
