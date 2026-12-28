package main

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"go.opentelemetry.io/otel/codes"
	sdktrace "go.opentelemetry.io/otel/sdk/trace"
	"go.opentelemetry.io/otel/sdk/trace/tracetest"

	"apps/backend/backoffice-bff/internal/core"
)

const typedRefreshToken = "refresh-que-nao-vaza"

// refusingIdentityServer recusa toda chamada com uma mensagem que repete o que a
// pessoa digitou, como a API do provedor faz, e confere que o contexto do trace
// não chega a ela.
func refusingIdentityServer(t *testing.T) string {
	t.Helper()
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if traceparent := r.Header.Get("Traceparent"); traceparent != "" {
			t.Errorf("o contexto do trace não vai à AWS: %s", traceparent)
		}
		w.Header().Set("Content-Type", "application/x-amz-json-1.1")
		w.Header().Set("X-Amzn-Requestid", "pedido-na-aws-1")
		w.WriteHeader(http.StatusBadRequest)
		body, _ := json.Marshal(map[string]string{
			"__type":  "NotAuthorizedException",
			"message": "Incorrect username or password: " + typedAccount + " " + typedPassword + " " + typedRefreshToken,
		})
		_, _ = w.Write(body)
	}))
	t.Cleanup(server.Close)
	return server.URL
}

func TestTraceAWSCallsMostraAChamadaSemOQueAPessoaDigitou(t *testing.T) {
	output := captureLogs(t, "debug")
	t.Setenv("AWS_REGION", "us-east-1")
	t.Setenv("AWS_ACCESS_KEY_ID", "test")
	t.Setenv("AWS_SECRET_ACCESS_KEY", "test")
	t.Setenv("AWS_ENDPOINT_URL", refusingIdentityServer(t))
	spans := tracetest.NewInMemoryExporter()
	traces := newTracing(sdktrace.WithSyncer(spans))
	services, err := awsClients(context.Background(), traces)
	if err != nil {
		t.Fatalf("clientes da AWS: %v", err)
	}
	settings, err := loadConfig(environment(localEnvironment()))
	if err != nil {
		t.Fatalf("configuração: %v", err)
	}
	protection, err := crossOriginProtection(settings.publicBaseURL)
	if err != nil {
		t.Fatalf("barreira de origem: %v", err)
	}
	settings.clientSecret = "segredo-do-client"
	provider := cognitoProvider(settings, services.identity)
	sessions := core.NewSessions(provider, &stubProvider{}, &stubAuthorizations{})
	routes := signInRoutes{access: accountAccess(settings, provider)}
	var metrics bytes.Buffer
	measured := measureRefusals(newRouter(authHandlers{sessions: sessions}, protection, routes), newMetricsWriter(&metrics, metricsService))
	router := traces.handler(measured)

	response := serveRequest(router, signInRequest())
	renewal := serveRequest(router, withCookie(httptest.NewRequest(http.MethodGet, "/auth/session", nil), refreshCookie, typedRefreshToken))
	serveRequest(router, withCookie(writingFromPanel(httptest.NewRequest(http.MethodPost, "/auth/logout", nil)), refreshCookie, typedRefreshToken))

	if response.Code != http.StatusUnauthorized {
		t.Fatalf("status esperado 401, recebido %d: %s", response.Code, output)
	}
	if renewal.Code != http.StatusUnauthorized {
		t.Fatalf("renovação: status esperado 401, recebido %d: %s", renewal.Code, output)
	}
	exported := spans.GetSpans()
	names := map[string]tracetest.SpanStub{}
	for _, span := range exported {
		names[span.Name] = span
	}
	call, found := names["Cognito Identity Provider.AdminInitiateAuth"]
	if !found {
		t.Fatalf("a chamada ao provedor deveria aparecer no trace: %v", names)
	}
	if call.Status.Code != codes.Error || call.Status.Description != "" {
		t.Fatalf("a recusa aparece sem a mensagem do provedor: %+v", call.Status)
	}
	for _, name := range []string{"GetTokensFromRefreshToken", "RevokeToken"} {
		_, found := names["Cognito Identity Provider."+name]
		if !found {
			t.Fatalf("a chamada %s deveria aparecer no trace: %v", name, names)
		}
	}
	written := fmt.Sprintf("%+v", exported)
	for _, secret := range []string{typedAccount, typedPassword, typedRefreshToken, "segredo-do-client", "pedido-na-aws-1"} {
		if strings.Contains(written, secret) || strings.Contains(output.String(), secret) || strings.Contains(metrics.String(), secret) {
			t.Fatalf("%q apareceu no trace, no log ou na medida", secret)
		}
	}
}

func TestTraceAWSCallsDesligadoNaoMudaAConfiguracao(t *testing.T) {
	t.Setenv("AWS_REGION", "us-east-1")
	var disabled *tracing

	services, err := awsClients(context.Background(), disabled)

	if err != nil || services.identity == nil {
		t.Fatalf("clientes inesperados: %v", err)
	}
}
