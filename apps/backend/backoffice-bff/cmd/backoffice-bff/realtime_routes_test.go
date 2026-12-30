package main

import (
	"bufio"
	"context"
	"encoding/base64"
	"maps"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"testing"

	"github.com/aws/aws-lambda-go/events"
	"github.com/awslabs/aws-lambda-go-api-proxy/httpadapter"

	"apps/backend/backoffice-bff/internal/core"
)

const bffContractPath = "../../openapi/openapi.yaml"

func TestRotasPropriasSeguemOContratoDoBFF(t *testing.T) {
	contract := contractOperations(t, bffContractPath)
	if len(contract) == 0 {
		t.Fatal("nenhuma operação lida do contrato do BFF: o formato do arquivo mudou")
	}
	signInPatterns := slices.Collect(maps.Keys(signInRoutes{}.handlers()))
	ownPatterns := slices.Concat(realtimeRoutePatterns, clientEventRoutePatterns, signInPatterns)

	for _, operation := range contract {
		if !slices.Contains(ownPatterns, operation) {
			t.Errorf("a operação %q do contrato do BFF não está registrada no router", operation)
		}
	}
	for _, pattern := range ownPatterns {
		if !slices.Contains(contract, pattern) {
			t.Errorf("a rota própria %q não está no contrato do BFF", pattern)
		}
	}
}

func TestBuildRouterRegistraOCanalDeTempoReal(t *testing.T) {
	router, _, err := buildRouter(context.Background(), environment(localEnvironment()), secretsFrom(secretWith(`{"client_secret":"x"}`), nil))
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	recorder := httptest.NewRecorder()

	router.ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, realtimeStreamPath+"?"+boardStream, nil))

	if recorder.Code != http.StatusUnauthorized || recorder.Header().Get("Content-Type") != "application/json" {
		t.Fatalf("sem sessão, o canal responde 401 em JSON, recebido %d", recorder.Code)
	}
}

func TestRealtimeStreamRecusaParametrosInvalidos(t *testing.T) {
	tooMany := strings.Repeat("&resource=board:b-1", maxWatchedResources+1)
	cases := map[string]string{
		"sem parâmetros":          "",
		"sem workspace":           "resource=board:b-1",
		"dois workspaces":         "workspaceId=ws-1&workspaceId=ws-2&resource=board:b-1",
		"workspace que sobe":      "workspaceId=..&resource=board:b-1",
		"workspace com barra":     "workspaceId=ws%2F1&resource=board:b-1",
		"workspace longo demais":  "workspaceId=" + strings.Repeat("w", maxIdentifierLength+1) + "&resource=board:b-1",
		"sem recurso":             "workspaceId=ws-1",
		"tipo desconhecido":       "workspaceId=ws-1&resource=lane:l-1",
		"recurso sem id":          "workspaceId=ws-1&resource=board:",
		"recurso sem dois pontos": "workspaceId=ws-1&resource=board",
		"tarefas de outra pessoa": "workspaceId=ws-1&resource=tasks:ana",
		"id com espaço":           "workspaceId=ws-1&resource=card:c%201",
		"recursos demais":         "workspaceId=ws-1" + tooMany,
	}
	for label, query := range cases {
		t.Run(label, func(t *testing.T) {
			owners := newRealtimeOwners()
			recorder := httptest.NewRecorder()

			realtimeRouter(&stubProvider{}, owners).ServeHTTP(recorder, streamRequest(query))

			response := recorder.Result()
			if response.StatusCode != http.StatusBadRequest || errorCode(t, response) != "invalid_input" {
				t.Fatalf("esperava 400 invalid_input, recebido %d", response.StatusCode)
			}
			if len(owners.board.asked())+len(owners.run.asked())+len(owners.task.asked()) != 0 {
				t.Fatal("parâmetro inválido não chega aos donos")
			}
		})
	}
}

func TestRealtimeStreamSemSessaoResponde401EmJSON(t *testing.T) {
	owners := newRealtimeOwners()
	recorder := httptest.NewRecorder()

	realtimeRouter(&stubProvider{}, owners).ServeHTTP(recorder,
		httptest.NewRequest(http.MethodGet, realtimeStreamPath+"?"+boardStream, nil))

	response := recorder.Result()
	if response.StatusCode != http.StatusUnauthorized || errorCode(t, response) != "unauthenticated" {
		t.Fatalf("esperava 401 unauthenticated, recebido %d", response.StatusCode)
	}
	if len(owners.board.asked()) != 0 {
		t.Fatal("sem token nenhum, os donos não são consultados")
	}
}

func TestRealtimeStreamResponde401EApagaOsCookiesQuandoARenovacaoERecusada(t *testing.T) {
	owners := newRealtimeOwners()
	owners.board.failWith(failingAlways(core.ErrUnauthenticated))
	provider := &stubProvider{refreshError: core.ErrUnauthenticated}
	recorder := httptest.NewRecorder()

	realtimeRouter(provider, owners).ServeHTTP(recorder, streamRequest(boardStream))

	response := recorder.Result()
	if response.StatusCode != http.StatusUnauthorized || errorCode(t, response) != "unauthenticated" {
		t.Fatalf("esperava 401 unauthenticated, recebido %d", response.StatusCode)
	}
	if cookie := cookieNamed(response, accessCookie); cookie == nil || cookie.MaxAge >= 0 {
		t.Fatal("a sessão recusada é apagada do navegador")
	}
}

func TestRealtimeStreamResponde502QuandoOProvedorFalhaAoRenovar(t *testing.T) {
	owners := newRealtimeOwners()
	owners.board.failWith(failingAlways(core.ErrUnauthenticated))
	provider := &stubProvider{refreshError: errProviderDown}
	recorder := httptest.NewRecorder()

	realtimeRouter(provider, owners).ServeHTTP(recorder, streamRequest(boardStream))

	response := recorder.Result()
	if response.StatusCode != http.StatusBadGateway || errorCode(t, response) != "identity_unavailable" {
		t.Fatalf("esperava 502 identity_unavailable, recebido %d", response.StatusCode)
	}
}

func TestRealtimeStreamPeloServidorDeVerdadeAtravessaOsMiddlewares(t *testing.T) {
	owners := newRealtimeOwners()
	server := httptest.NewServer(realtimeRouter(&stubProvider{}, owners))
	defer server.Close()
	request, err := http.NewRequest(http.MethodGet, server.URL+realtimeStreamPath+"?"+boardStream, nil)
	if err != nil {
		t.Fatalf("pedido inválido: %v", err)
	}
	signedIn(request)

	response, err := server.Client().Do(request)
	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	defer response.Body.Close()

	if response.StatusCode != http.StatusOK || response.Header.Get("Content-Type") != "text/event-stream" {
		t.Fatalf("status ou tipo inesperado: %d %q", response.StatusCode, response.Header.Get("Content-Type"))
	}
	if response.Header.Get("Cache-Control") != "no-cache, no-transform" {
		t.Fatalf("cabeçalho de cache inesperado: %q", response.Header.Get("Cache-Control"))
	}
	if opening := readUntilReady(t, bufio.NewReader(response.Body)); !strings.Contains(opening, "retry: 3000") {
		t.Fatalf("a abertura chega antes do fim da resposta, com o retry: %q", opening)
	}
}

// NOTE: lê o fluxo linha a linha até o fim do bloco do ready; o resto do fluxo
// não chega a ser lido, e o cliente sai ao fechar o corpo.
func readUntilReady(t *testing.T, reader *bufio.Reader) string {
	t.Helper()
	var opening strings.Builder
	sawReady := false
	for {
		line, err := reader.ReadString('\n')
		if err != nil {
			t.Fatalf("o fluxo terminou antes do ready: %v (%q)", err, opening.String())
		}
		opening.WriteString(line)
		if line == "event: ready\n" {
			sawReady = true
		}
		if sawReady && line == "\n" {
			return opening.String()
		}
	}
}

func TestRealtimeStreamNoModoLambdaDevolveAAberturaETermina(t *testing.T) {
	event := events.APIGatewayV2HTTPRequest{
		RawPath:        realtimeStreamPath,
		RawQueryString: boardStream,
		Cookies:        []string{accessCookie + "=token-da-ana"},
		RequestContext: events.APIGatewayV2HTTPRequestContext{
			HTTP: events.APIGatewayV2HTTPRequestContextHTTPDescription{Method: http.MethodGet, Path: realtimeStreamPath},
		},
	}
	output := captureLogs(t, "info")

	response, err := httpadapter.NewV2(realtimeRouter(&stubProvider{}, newRealtimeOwners())).ProxyWithContext(context.Background(), event)

	if err != nil || response.StatusCode != http.StatusOK {
		t.Fatalf("resposta inesperada: %d, %v", response.StatusCode, err)
	}
	frames := sseFrames(response.Body)
	if len(frames) != 2 || frames[0].retry != "3000" || frames[1].event != "ready" {
		t.Fatalf("sem fluxo, a Lambda devolve só a abertura: %q", response.Body)
	}
	if reason := endReason(t, output); reason != string(endStreamingUnsupported) {
		t.Fatalf("motivo inesperado no log: %q", reason)
	}
}

func TestResumePointVoltaDoLastEventIDComOsMesmosCursores(t *testing.T) {
	cursors := map[core.ChangeOwner]string{core.OwnerBoard: "b/7", core.OwnerRun: "r 9", core.OwnerTask: "t+1"}

	encoded := encodeResumePoint(cursors)

	if strings.ContainsAny(encoded, "\n\r:= +/") {
		t.Fatalf("o id do evento não pode quebrar o quadro do SSE: %q", encoded)
	}
	if decoded := decodeResumePoint(encoded); !maps.Equal(decoded, cursors) {
		t.Fatalf("cursores inesperados: %v", decoded)
	}
}

func TestResumePointInvalidoValeComoAusente(t *testing.T) {
	encode := func(raw string) string { return base64.RawURLEncoding.EncodeToString([]byte(raw)) }
	cases := map[string]string{
		"vazio":                   "",
		"longo demais":            strings.Repeat("a", maxResumePointLength+1),
		"base64 inválido":         "não é base64!",
		"JSON inválido":           encode(`{"board":`),
		"lista no lugar do mapa":  encode(`["board"]`),
		"dono desconhecido":       encode(`{"process":"1"}`),
		"cursor vazio":            encode(`{"board":""}`),
		"cursor longo demais":     encode(`{"board":"` + strings.Repeat("c", maxOwnerCursorLength+1) + `"}`),
		"um válido e um inválido": encode(`{"board":"1","lane":"2"}`),
	}
	for label, lastEventID := range cases {
		t.Run(label, func(t *testing.T) {
			if decoded := decodeResumePoint(lastEventID); decoded != nil {
				t.Fatalf("esperava ausente, recebido %v", decoded)
			}
		})
	}
}

func TestParseResourceAceitaAsSugestoesSemID(t *testing.T) {
	watched, ok := parseResource("suggestions")

	if !ok || watched != (core.WatchedResource{Kind: core.WatchedSuggestions}) {
		t.Fatalf("esperava o recurso das sugestões, recebido %+v (%v)", watched, ok)
	}
}
