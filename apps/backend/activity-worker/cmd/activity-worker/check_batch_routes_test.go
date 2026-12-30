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

type stubBatchChecker struct {
	outcome core.BatchOutcome
	err     error
	got     core.CheckBatch
}

func (s *stubBatchChecker) CheckBatch(ctx context.Context, batch core.CheckBatch) (core.BatchOutcome, error) {
	if _, bounded := ctx.Deadline(); !bounded {
		return core.BatchOutcome{}, errors.New("sem prazo")
	}
	s.got = batch
	return s.outcome, s.err
}

const batchBodyJSON = `{"personId":"p1","purpose":"deciding","items":[` +
	`{"connectionId":"c1","path":"/cpf/{valor}","value":"11122233344"},` +
	`{"connectionId":"c2","path":"/cnpj/{valor}","value":"55566677788"},` +
	`{"connectionId":"c1","path":"/cpf/{valor}","value":"11122233344"}]}`

type postedBatch struct {
	recorder *httptest.ResponseRecorder
	logs     string
	metrics  string
}

func postBatch(t *testing.T, checker *stubBatchChecker, authorization, body string) postedBatch {
	t.Helper()
	var logs, metrics bytes.Buffer
	router := newCheckRouter(checkHandler{
		verifier: stubVerifier{caller: machineauth.CallerRun},
		batches:  checker,
		metrics:  newMetricsWriter(&metrics, metricsService),
		logger:   newLogger(&logs, slog.LevelInfo),
	})
	request := httptest.NewRequest(http.MethodPost, "/v1/workspaces/w1/field-check-batches", strings.NewReader(body))
	if authorization != "" {
		request.Header.Set("Authorization", authorization)
	}
	recorder := httptest.NewRecorder()
	router.ServeHTTP(recorder, request)
	return postedBatch{recorder: recorder, logs: logs.String(), metrics: metrics.String()}
}

func assertContains(t *testing.T, text string, parts ...string) {
	t.Helper()
	for _, part := range parts {
		if !strings.Contains(text, part) {
			t.Errorf("sem %s: %s", part, text)
		}
	}
}

func assertNoFieldValue(t *testing.T, posted postedBatch) {
	t.Helper()
	for _, secret := range []string{"11122233344", "55566677788", "/cpf/", "/cnpj/"} {
		if strings.Contains(posted.logs+posted.metrics, secret) {
			t.Errorf("vazou %s: %s %s", secret, posted.logs, posted.metrics)
		}
	}
}

func TestRotaDoLoteRespondeUmResultadoPorItemEmOrdem(t *testing.T) {
	accepted := core.CheckOutcome{Verdict: core.VerdictAccepted}
	down := core.CheckOutcome{Verdict: core.VerdictUnavailable, Code: core.CheckCallFailed}
	checker := &stubBatchChecker{outcome: core.BatchOutcome{
		Items:    []core.CheckOutcome{accepted, down, down},
		Distinct: []core.CheckOutcome{accepted, down},
	}}

	posted := postBatch(t, checker, "Bearer t", batchBodyJSON)

	want := `{"results":[{"result":"accepted"},{"result":"unavailable"},{"result":"unavailable"}]}`
	if posted.recorder.Code != http.StatusOK || strings.TrimSpace(posted.recorder.Body.String()) != want {
		t.Fatalf("%d %s", posted.recorder.Code, posted.recorder.Body.String())
	}
	if checker.got.WorkspaceID != "w1" || checker.got.PersonID != "p1" || checker.got.Purpose != core.PurposeDeciding || len(checker.got.Items) != 3 {
		t.Errorf("pedido = %+v", checker.got)
	}
	item := core.CheckItem{ConnectionID: "c2", Path: "/cnpj/{valor}", Value: "55566677788"}
	if checker.got.Items[1] != item {
		t.Errorf("item = %+v", checker.got.Items[1])
	}
	if strings.Count(posted.logs, "\n") != 1 {
		t.Errorf("uma linha por lote: %s", posted.logs)
	}
	assertContains(t, posted.logs, `"message":"field_check_batch"`, `"caller":"run"`, `"workspaceId":"w1"`, `"personId":"p1"`, `"purpose":"deciding"`,
		`"connectionId":"c1,c2"`, `"cells":3`, `"distinct":2`, `"accepted":1`, `"refused":0`, `"unavailable":1`,
		`"codes":"call_failed=1"`, `"result":"ok"`, `"durationMs":`)
	assertContains(t, posted.metrics, `"FieldCheckBatchAccepted":1`, `"FieldCheckBatchRefused":0`, `"FieldCheckBatchUnavailable":1`,
		`"FieldCheckBatchFailures":0`, `"FieldCheckBatchDuration":`)
	assertNoFieldValue(t, posted)
}

func TestRotaDoLoteContaAVagaQueNaoLiberou(t *testing.T) {
	accepted := core.CheckOutcome{Verdict: core.VerdictAccepted}
	checker := &stubBatchChecker{outcome: core.BatchOutcome{
		Items:           []core.CheckOutcome{accepted},
		Distinct:        []core.CheckOutcome{accepted},
		ReleaseFailures: 2,
	}}

	posted := postBatch(t, checker, "Bearer t", batchBodyJSON)

	assertContains(t, posted.logs, `"codes":"release_failed=2"`)
}

func TestRotaDoLoteRecusa(t *testing.T) {
	cases := map[string]struct {
		err           error
		authorization string
		body          string
		status        int
		code          string
		message       string
	}{
		"sem token":    {nil, "", batchBodyJSON, http.StatusUnauthorized, "unauthenticated", ""},
		"corpo ruim":   {nil, "Bearer t", "{", http.StatusBadRequest, "invalid_input", ""},
		"corpo grande": {nil, "Bearer t", `{"personId":"` + strings.Repeat("a", maxBatchBody) + `"}`, http.StatusBadRequest, "invalid_input", ""},
		"inválido":     {core.ErrInvalidCheck, "Bearer t", batchBodyJSON, http.StatusBadRequest, "invalid_input", ""},
		"teto":         {&core.TooManyValuesError{Count: 61, Limit: 50}, "Bearer t", batchBodyJSON, http.StatusBadRequest, "too_many_checked_values", "61 valores distintos a conferir; o limite é 50"},
		"limite":       {core.ErrCheckLimited, "Bearer t", batchBodyJSON, http.StatusTooManyRequests, "rate_limited", ""},
	}
	for name, c := range cases {
		t.Run(name, func(t *testing.T) {
			posted := postBatch(t, &stubBatchChecker{err: c.err}, c.authorization, c.body)

			body := posted.recorder.Body.String()
			if posted.recorder.Code != c.status {
				t.Fatalf("%d %s", posted.recorder.Code, body)
			}
			assertContains(t, body, `"code":"`+c.code+`"`, c.message, `"requestId":"`)
			assertContains(t, posted.logs, `"`+c.code+`"`, `"requestId":"`)
			assertNoFieldValue(t, posted)
		})
	}
}

func TestRotaDoLoteMedeARecusaPorLimite(t *testing.T) {
	posted := postBatch(t, &stubBatchChecker{err: core.ErrCheckLimited}, "Bearer t", batchBodyJSON)

	assertContains(t, posted.metrics, `"FieldCheckBatchFailures":1`, `"result":"rate_limited"`, `"workspaceId":"w1"`)
}

func TestRotaDoLoteNaoMedeOPedidoInvalido(t *testing.T) {
	posted := postBatch(t, &stubBatchChecker{err: core.ErrInvalidCheck}, "Bearer t", batchBodyJSON)

	if posted.recorder.Code != http.StatusBadRequest || strings.TrimSpace(posted.metrics) != "" {
		t.Errorf("%d %s", posted.recorder.Code, posted.metrics)
	}
}
