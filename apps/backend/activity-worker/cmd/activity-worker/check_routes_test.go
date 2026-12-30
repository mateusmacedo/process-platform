package main

import (
	"bytes"
	"context"
	"errors"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/machineauth"
)

type stubVerifier struct {
	err    error
	caller machineauth.Caller
}

func (s stubVerifier) Verify(context.Context, string) (machineauth.Caller, error) {
	return s.caller, s.err
}

type stubChecker struct {
	outcome core.CheckOutcome
	err     error
	got     core.CheckRequest
}

func (s *stubChecker) Check(ctx context.Context, request core.CheckRequest) (core.CheckOutcome, error) {
	if _, bounded := ctx.Deadline(); !bounded {
		return core.CheckOutcome{}, errors.New("sem prazo")
	}
	s.got = request
	return s.outcome, s.err
}

const checkBodyJSON = `{"connectionId":"c1","path":"/cpf/{valor}","value":"11122233344","personId":"p1","purpose":"typing"}`

func postCheck(t *testing.T, verifier stubVerifier, checker *stubChecker, authorization, body string) (*httptest.ResponseRecorder, string) {
	t.Helper()
	var logs bytes.Buffer
	router := newCheckRouter(checkHandler{verifier: verifier, checker: checker, logger: newLogger(&logs, slog.LevelInfo)})
	request := httptest.NewRequest(http.MethodPost, "/v1/workspaces/w1/field-checks", strings.NewReader(body))
	if authorization != "" {
		request.Header.Set("Authorization", authorization)
	}
	recorder := httptest.NewRecorder()
	router.ServeHTTP(recorder, request)
	return recorder, logs.String()
}

func TestRotaDaConferenciaRespondeOVeredito(t *testing.T) {
	checker := &stubChecker{outcome: core.CheckOutcome{Verdict: core.VerdictRefused}}

	recorder, logs := postCheck(t, stubVerifier{}, checker, "Bearer t", checkBodyJSON)

	if recorder.Code != http.StatusOK || strings.TrimSpace(recorder.Body.String()) != `{"result":"refused"}` {
		t.Fatalf("%d %s", recorder.Code, recorder.Body.String())
	}
	want := core.CheckRequest{WorkspaceID: "w1", ConnectionID: "c1", Path: "/cpf/{valor}", Value: "11122233344", PersonID: "p1", Purpose: core.PurposeTyping}
	if checker.got != want {
		t.Errorf("pedido = %+v", checker.got)
	}
	for _, part := range []string{`"connectionId":"c1"`, `"personId":"p1"`, `"result":"refused"`, `"workspaceId":"w1"`, `"durationMs":`} {
		if !strings.Contains(logs, part) {
			t.Errorf("log sem %s: %s", part, logs)
		}
	}
	for _, secret := range []string{"11122233344", "/cpf/"} {
		if strings.Contains(logs, secret) {
			t.Errorf("log com %s: %s", secret, logs)
		}
	}
}

func TestRotaDaConferenciaRecusa(t *testing.T) {
	cases := map[string]struct {
		verifier      stubVerifier
		err           error
		authorization string
		body          string
		status        int
		code          string
	}{
		"sem token":      {stubVerifier{}, nil, "", checkBodyJSON, http.StatusUnauthorized, "unauthenticated"},
		"token inválido": {stubVerifier{err: machineauth.ErrUnauthenticated}, nil, "Bearer t", checkBodyJSON, http.StatusUnauthorized, "unauthenticated"},
		"outro cliente":  {stubVerifier{err: machineauth.ErrForbidden}, nil, "Bearer t", checkBodyJSON, http.StatusForbidden, "forbidden"},
		"sem chaves":     {stubVerifier{err: machineauth.ErrKeysUnavailable}, nil, "Bearer t", checkBodyJSON, http.StatusServiceUnavailable, "keys_unavailable"},
		"corpo ruim":     {stubVerifier{}, nil, "Bearer t", "{", http.StatusBadRequest, "invalid_input"},
		"corpo grande":   {stubVerifier{}, nil, "Bearer t", `{"value":"` + strings.Repeat("a", 5000) + `"}`, http.StatusBadRequest, "invalid_input"},
		"inválido":       {stubVerifier{}, core.ErrInvalidCheck, "Bearer t", checkBodyJSON, http.StatusBadRequest, "invalid_input"},
		"limite":         {stubVerifier{}, core.ErrCheckLimited, "Bearer t", checkBodyJSON, http.StatusTooManyRequests, "rate_limited"},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			recorder, logs := postCheck(t, c.verifier, &stubChecker{err: c.err}, c.authorization, c.body)

			if recorder.Code != c.status || !strings.Contains(recorder.Body.String(), `"code":"`+c.code+`"`) || !strings.Contains(recorder.Body.String(), `"requestId":"`) {
				t.Fatalf("%d %s", recorder.Code, recorder.Body.String())
			}
			if !strings.Contains(logs, `"`+c.code+`"`) || !strings.Contains(logs, `"requestId":"`) {
				t.Errorf("recusa sem rastro: %s", logs)
			}
		})
	}
}

func TestRotaDeSaudeDaFuncao(t *testing.T) {
	recorder := httptest.NewRecorder()

	newCheckRouter(checkHandler{}).ServeHTTP(recorder, httptest.NewRequest(http.MethodGet, "/health", nil))

	if recorder.Code != http.StatusNoContent {
		t.Fatalf("status = %d", recorder.Code)
	}
}
