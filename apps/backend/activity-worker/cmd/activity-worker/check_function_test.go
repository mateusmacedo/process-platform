package main

import (
	"bytes"
	"context"
	"crypto/rand"
	"crypto/rsa"
	"encoding/json"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"slices"
	"strings"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/aws/aws-lambda-go/events"
	"github.com/go-jose/go-jose/v4"
	"go.opentelemetry.io/otel/attribute"
	"go.opentelemetry.io/otel/sdk/trace/tracetest"
	"go.opentelemetry.io/otel/trace"

	"apps/backend/activity-worker/internal/machineauth"
)

const (
	testIssuer   = "https://issuer.example.com/pool"
	checkedValue = "11122233344"
	apiSecret    = "segredo-da-api-externa"
	awsPath      = "/"
)

// checkWorld é um servidor só com o que a função alcança: o provedor, o
// process, a API externa, o Secrets Manager e o DynamoDB.
type checkWorld struct {
	server      *httptest.Server
	key         *rsa.PrivateKey
	secretReply string
	secretSent  atomic.Bool
	traceSent   sync.Map
}

func newCheckWorld(t *testing.T) *checkWorld {
	t.Helper()
	key, err := rsa.GenerateKey(rand.Reader, 2048)
	if err != nil {
		t.Fatalf("chave: %v", err)
	}
	world := &checkWorld{key: key, secretReply: `{"client_secret":"s"}`}
	world.server = httptest.NewServer(http.HandlerFunc(world.serve))
	t.Cleanup(world.server.Close)
	t.Setenv("AWS_ENDPOINT_URL", world.server.URL)
	t.Setenv("AWS_REGION", "us-east-1")
	t.Setenv("AWS_ACCESS_KEY_ID", "test")
	t.Setenv("AWS_SECRET_ACCESS_KEY", "test")
	return world
}

func (w *checkWorld) serve(response http.ResponseWriter, r *http.Request) {
	w.traceSent.Store(r.URL.Path, r.Header.Get("Traceparent"))
	response.Header().Set("Content-Type", "application/json")
	target := r.Header.Get("X-Amz-Target")
	switch {
	case strings.HasPrefix(target, "secretsmanager."):
		_ = json.NewEncoder(response).Encode(map[string]string{"SecretString": w.secretFor(r)})
	case strings.HasPrefix(target, "DynamoDB_"):
		_, _ = io.WriteString(response, `{}`)
	case r.URL.Path == "/.well-known/jwks.json":
		_ = json.NewEncoder(response).Encode(jose.JSONWebKeySet{Keys: []jose.JSONWebKey{{Key: &w.key.PublicKey, KeyID: "k1", Algorithm: string(jose.RS256), Use: "sig"}}})
	case r.URL.Path == "/oauth2/token":
		_, _ = io.WriteString(response, `{"access_token":"m","token_type":"Bearer","expires_in":3600}`)
	case r.URL.Path == "/v1/workspaces/w1/connections/c1":
		_ = json.NewEncoder(response).Encode(map[string]any{"connectionId": "c1", "type": "http", "destination": w.server.URL + "/api", "capacity": 2, "ratePerMinute": 10})
	case r.URL.Path == "/v1/workspaces/w1/connections/c2":
		_ = json.NewEncoder(response).Encode(map[string]any{"connectionId": "c2", "type": "http", "destination": w.server.URL + "/fora", "capacity": 2, "ratePerMinute": 10, "authHeader": "X-Api-Key", "secretConfigured": true})
	case r.URL.Path == "/fora/cpf/"+checkedValue:
		if r.Header.Get("X-Api-Key") == apiSecret {
			w.secretSent.Store(true)
		}
		panic(http.ErrAbortHandler)
	case r.URL.Path == "/api/cpf/"+checkedValue:
		response.WriteHeader(http.StatusNotFound)
	default:
		response.WriteHeader(http.StatusTeapot)
	}
}

func (w *checkWorld) secretFor(r *http.Request) string {
	var input struct{ SecretId string }
	_ = json.NewDecoder(r.Body).Decode(&input)
	if input.SecretId == "arn:client" {
		return w.secretReply
	}
	return apiSecret
}

func (w *checkWorld) environment() map[string]string {
	host := strings.TrimPrefix(w.server.URL, "http://")
	return map[string]string{
		"AWS_LAMBDA_RUNTIME_API":   "127.0.0.1:1",
		"STAGE":                    "local",
		"AWS_ENDPOINT_URL":         w.server.URL,
		"HTTP_PRIVATE_ALLOWLIST":   host,
		"OIDC_ISSUER":              testIssuer,
		"OIDC_URL":                 w.server.URL,
		"OAUTH_BASE_URL":           w.server.URL,
		"TASK_CLIENT_ID":           "task",
		"RUN_CLIENT_ID":            "run",
		"WORKER_CLIENT_ID":         "worker",
		"WORKER_CLIENT_SECRET_ARN": "arn:client",
		"PROCESS_BASE_URL":         w.server.URL,
		"ACTIVITY_TABLE_NAME":      "t",
		"CONNECTION_SECRET_PREFIX": "p/",
	}
}

func (w *checkWorld) taskToken(t *testing.T) string {
	t.Helper()
	signer, err := jose.NewSigner(jose.SigningKey{Algorithm: jose.RS256, Key: jose.JSONWebKey{Key: w.key, KeyID: "k1"}}, nil)
	if err != nil {
		t.Fatalf("assinador: %v", err)
	}
	content, err := json.Marshal(map[string]any{
		"iss": testIssuer, "exp": time.Now().Add(time.Hour).Unix(),
		"token_use": "access", "client_id": "task", "scope": machineauth.CheckScope,
	})
	if err != nil {
		t.Fatalf("claims: %v", err)
	}
	signed, err := signer.Sign(content)
	if err != nil {
		t.Fatalf("assinar: %v", err)
	}
	compact, err := signed.CompactSerialize()
	if err != nil {
		t.Fatalf("serializar: %v", err)
	}
	return compact
}

type lambdaHandler = func(context.Context, events.APIGatewayV2HTTPRequest) (events.APIGatewayV2HTTPResponse, error)

func captureLambda(t *testing.T) *lambdaHandler {
	t.Helper()
	var captured lambdaHandler
	original := startLambda
	startLambda = func(handler any) {
		captured, _ = handler.(func(context.Context, events.APIGatewayV2HTTPRequest) (events.APIGatewayV2HTTPResponse, error))
	}
	t.Cleanup(func() { startLambda = original })
	return &captured
}

func (w *checkWorld) checkEvent(t *testing.T, connectionID string) events.APIGatewayV2HTTPRequest {
	t.Helper()
	const path = "/v1/workspaces/w1/field-checks"
	return events.APIGatewayV2HTTPRequest{
		Version: "2.0",
		RawPath: path,
		Headers: map[string]string{"authorization": "Bearer " + w.taskToken(t)},
		Body:    `{"connectionId":"` + connectionID + `","path":"/cpf/{valor}","value":"` + checkedValue + `","personId":"p1","purpose":"deciding"}`,
		RequestContext: events.APIGatewayV2HTTPRequestContext{
			HTTP: events.APIGatewayV2HTTPRequestContextHTTPDescription{Method: http.MethodPost, Path: path},
		},
	}
}

func startCheckLambda(t *testing.T, world *checkWorld, logs *bytes.Buffer) lambdaHandler {
	t.Helper()
	captured := captureLambda(t)
	if code := run(context.Background(), nil, env(world.environment()), logs); code != exitOK || *captured == nil {
		t.Fatalf("run = %d: %s", code, logs.String())
	}
	return *captured
}

func (w *checkWorld) assertFailedWithTheSecret(t *testing.T, logs string) {
	t.Helper()
	if !w.secretSent.Load() || !strings.Contains(logs, `"code":"call_failed"`) {
		t.Fatalf("a chamada com o segredo não falhou na rede: %s", logs)
	}
}

func (w *checkWorld) assertNothingHidden(t *testing.T, logs string) {
	t.Helper()
	host := strings.TrimPrefix(w.server.URL, "http://")
	for _, hidden := range []string{checkedValue, apiSecret, host, "/cpf/"} {
		if strings.Contains(logs, hidden) {
			t.Errorf("o log leva %q: %s", hidden, logs)
		}
	}
}

func TestRunNaLambdaConfereOCampoDePontaAPonta(t *testing.T) {
	cases := map[string]struct {
		connectionID    string
		result          string
		failsWithSecret bool
	}{
		"a API recusa":         {connectionID: "c1", result: "refused"},
		"a API derruba a rede": {connectionID: "c2", result: "unavailable", failsWithSecret: true},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			world := newCheckWorld(t)
			var logs bytes.Buffer
			handle := startCheckLambda(t, world, &logs)

			response, err := handle(context.Background(), world.checkEvent(t, c.connectionID))

			if err != nil || response.StatusCode != http.StatusOK || strings.TrimSpace(response.Body) != `{"result":"`+c.result+`"}` {
				t.Fatalf("%d %s %v: %s", response.StatusCode, response.Body, err, logs.String())
			}
			if c.failsWithSecret {
				world.assertFailedWithTheSecret(t, logs.String())
			}
			world.assertNothingHidden(t, logs.String())
		})
	}
}

func TestRunNaLambdaNaoSobe(t *testing.T) {
	cases := map[string]struct {
		secret string
		change func(map[string]string)
		logged string
	}{
		"sem configuração":  {`{"client_secret":"s"}`, func(values map[string]string) { delete(values, "OIDC_ISSUER") }, "config_invalid"},
		"segredo sem campo": {`{}`, func(map[string]string) {}, "worker_failed"},
		"segredo sem forma": {`x`, func(map[string]string) {}, "worker_failed"},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			world := newCheckWorld(t)
			world.secretReply = c.secret
			captured := captureLambda(t)
			values := world.environment()
			c.change(values)
			var logs bytes.Buffer

			code := run(context.Background(), nil, env(values), &logs)

			if code != exitError || *captured != nil || !strings.Contains(logs.String(), c.logged) {
				t.Fatalf("run = %d: %s", code, logs.String())
			}
		})
	}
}

func TestConferenciaContinuaOTraceDoTaskSoAteOProcess(t *testing.T) {
	world := newCheckWorld(t)
	cfg, err := loadCheckConfig(env(world.environment()))
	if err != nil {
		t.Fatalf("configuração: %v", err)
	}
	traces, exporter := inMemoryTracing(t)
	var logs bytes.Buffer
	router, err := buildCheckRouter(context.Background(), cfg, checkObservers{logger: newLogger(&logs, slog.LevelInfo), traces: traces})
	if err != nil {
		t.Fatalf("montar a conferência: %v", err)
	}
	event := world.checkEvent(t, "c1")
	request := httptest.NewRequest(http.MethodPost, event.RawPath, strings.NewReader(event.Body))
	request.Header.Set("Authorization", event.Headers["authorization"])
	request.Header.Set("Traceparent", "00-"+javaTraceID+"-"+javaSpanID+"-01")
	recorder := httptest.NewRecorder()

	router.ServeHTTP(recorder, request)
	router.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, healthPath, nil))

	if recorder.Code != http.StatusOK || !strings.Contains(logs.String(), `"traceId":"`+javaTraceID+`"`) {
		t.Fatalf("%d %s: %s", recorder.Code, recorder.Body.String(), logs.String())
	}
	if sent, _ := world.traceSent.Load("/v1/workspaces/w1/connections/c1"); !strings.Contains(sent.(string), javaTraceID) {
		t.Errorf("o process recebeu o trace %q", sent)
	}
	for _, outside := range []string{"/.well-known/jwks.json", "/oauth2/token", "/api/cpf/" + checkedValue, awsPath} {
		if sent, called := world.traceSent.Load(outside); !called || sent != "" {
			t.Errorf("%s: chamado %v, trace %q", outside, called, sent)
		}
	}
	assertTracedWithoutTheValue(t, exporter.GetSpans())
	assertNamedAfterTheRoute(t, exporter.GetSpans())
}

func assertNamedAfterTheRoute(t *testing.T, spans tracetest.SpanStubs) {
	t.Helper()
	const route = "/v1/workspaces/{workspaceId}/field-checks"
	for _, span := range spans {
		if span.SpanKind != trace.SpanKindServer {
			continue
		}
		if span.Name != "POST "+route || !slices.Contains(span.Attributes, attribute.String("http.route", route)) {
			t.Errorf("span da rota %q com os atributos %v", span.Name, span.Attributes)
		}
	}
}

func assertTracedWithoutTheValue(t *testing.T, spans tracetest.SpanStubs) {
	t.Helper()
	awsCalls := 0
	for _, span := range spans {
		if strings.HasPrefix(span.Name, "DynamoDB.") {
			awsCalls++
		}
		if span.SpanContext.TraceID().String() != javaTraceID {
			t.Errorf("span %s fora do trace do task", span.Name)
		}
		for _, attribute := range span.Attributes {
			if strings.Contains(attribute.Value.Emit(), checkedValue) {
				t.Errorf("o span %s leva o valor em %s", span.Name, attribute.Key)
			}
		}
	}
	if awsCalls == 0 || len(spans)-awsCalls != 2 {
		t.Fatalf("esperava a rota, a leitura no process e as chamadas ao DynamoDB: %v", spanNames(spans))
	}
}

func spanNames(spans tracetest.SpanStubs) []string {
	names := make([]string, 0, len(spans))
	for _, span := range spans {
		names = append(names, span.Name)
	}
	return names
}
