package main

import (
	"context"
	"crypto/rand"
	"encoding/json"
	"errors"
	"log/slog"
	"net/http"
	"strings"
	"time"

	"github.com/aws/aws-lambda-go/lambdacontext"
	"go.opentelemetry.io/contrib/instrumentation/net/http/otelhttp"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/machineauth"
)

// WHY: o task dá 8 s à conferência inteira; a função responde antes disso, e o
// que não coube vira indisponível.
const checkDeadline = 7500 * time.Millisecond

const (
	maxCheckBody = 4 * 1024
	bearerPrefix = "Bearer "
)

type tokenVerifier interface {
	Verify(ctx context.Context, rawToken string) (machineauth.Caller, error)
}

type fieldChecker interface {
	Check(ctx context.Context, request core.CheckRequest) (core.CheckOutcome, error)
}

type checkHandler struct {
	verifier tokenVerifier
	checker  fieldChecker
	batches  batchChecker
	metrics  *metricsWriter
	logger   *slog.Logger
}

func newCheckRouter(handler checkHandler) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET "+healthPath, health)
	mux.Handle("POST /v1/workspaces/{workspaceId}/field-checks", handler)
	mux.HandleFunc("POST /v1/workspaces/{workspaceId}/field-check-batches", handler.serveBatch)
	return otelhttp.RouteMiddleware(mux)
}

type checkBody struct {
	ConnectionID string            `json:"connectionId"`
	Path         string            `json:"path"`
	Value        string            `json:"value"`
	PersonID     string            `json:"personId"`
	Purpose      core.CheckPurpose `json:"purpose"`
}

type checkResponse struct {
	Result core.Verdict `json:"result"`
}

type checkErrorResponse struct {
	Error checkErrorDetail `json:"error"`
}

type checkErrorDetail struct {
	Code      string `json:"code"`
	Message   string `json:"message"`
	RequestID string `json:"requestId"`
}

type checkFailure struct {
	status  int
	code    string
	message string
}

var (
	failureUnauthenticated = checkFailure{http.StatusUnauthorized, "unauthenticated", "Token ausente ou inválido"}
	failureForbidden       = checkFailure{http.StatusForbidden, "forbidden", "Este token não confere campos"}
	failureInvalid         = checkFailure{http.StatusBadRequest, "invalid_input", "O pedido de conferência é inválido"}
	failureLimited         = checkFailure{http.StatusTooManyRequests, "rate_limited", "Limite de conferências atingido; tente daqui a um minuto"}
	failureKeys            = checkFailure{http.StatusServiceUnavailable, "keys_unavailable", "Não deu para conferir o token; tente de novo"}
)

// ServeHTTP autentica, confere e registra o resultado. O log nunca leva o
// valor, o endereço nem o segredo.
func (h checkHandler) ServeHTTP(w http.ResponseWriter, r *http.Request) {
	started := time.Now()
	requestID := requestIDFor(r)
	ctx, cancel := context.WithTimeout(r.Context(), checkDeadline)
	defer cancel()

	if _, failure, failed := h.authorize(ctx, r); failed {
		h.deny(ctx, w, requestID, failure)
		return
	}
	request, err := readCheckRequest(w, r)
	if err != nil {
		h.deny(ctx, w, requestID, failureInvalid)
		return
	}
	outcome, err := h.checker.Check(ctx, request)
	h.record(ctx, requestID, request, outcome, err, time.Since(started))
	if err != nil {
		writeCheckFailure(w, requestID, checkFailureFor(err))
		return
	}
	writeCheckJSON(w, http.StatusOK, checkResponse{Result: outcome.Verdict})
}

// deny recusa o pedido que nem chegou à conferência e deixa rastro dele; o
// motivo vai só como código, porque o texto do erro pode citar o token.
func (h checkHandler) deny(ctx context.Context, w http.ResponseWriter, requestID string, failure checkFailure) {
	h.logger.WarnContext(ctx, "field_check_denied", "requestId", requestID, "code", failure.code)
	writeCheckFailure(w, requestID, failure)
}

func readCheckRequest(w http.ResponseWriter, r *http.Request) (core.CheckRequest, error) {
	var body checkBody
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxCheckBody)).Decode(&body); err != nil {
		return core.CheckRequest{}, err
	}
	return core.CheckRequest{
		WorkspaceID:  r.PathValue("workspaceId"),
		ConnectionID: body.ConnectionID,
		Path:         body.Path,
		Value:        body.Value,
		PersonID:     body.PersonID,
		Purpose:      body.Purpose,
	}, nil
}

func (h checkHandler) record(ctx context.Context, requestID string, request core.CheckRequest, outcome core.CheckOutcome, err error, elapsed time.Duration) {
	result := string(outcome.Verdict)
	if err != nil {
		result = checkFailureFor(err).code
	}
	h.logger.InfoContext(ctx, "field_check",
		"requestId", requestID,
		"workspaceId", request.WorkspaceID,
		"connectionId", request.ConnectionID,
		"personId", request.PersonID,
		"result", result,
		"code", outcome.Code,
		"durationMs", elapsed.Milliseconds(),
	)
}

func (h checkHandler) authorize(ctx context.Context, r *http.Request) (machineauth.Caller, checkFailure, bool) {
	token, found := strings.CutPrefix(r.Header.Get("Authorization"), bearerPrefix)
	if !found || token == "" {
		return "", failureUnauthenticated, true
	}
	caller, err := h.verifier.Verify(ctx, token)
	switch {
	case err == nil:
		return caller, checkFailure{}, false
	case errors.Is(err, machineauth.ErrForbidden):
		return "", failureForbidden, true
	case errors.Is(err, machineauth.ErrKeysUnavailable):
		return "", failureKeys, true
	default:
		return "", failureUnauthenticated, true
	}
}

func checkFailureFor(err error) checkFailure {
	if errors.Is(err, core.ErrCheckLimited) {
		return failureLimited
	}
	return failureInvalid
}

func writeCheckFailure(w http.ResponseWriter, requestID string, failure checkFailure) {
	writeCheckJSON(w, failure.status, checkErrorResponse{Error: checkErrorDetail{
		Code:      failure.code,
		Message:   failure.message,
		RequestID: requestID,
	}})
}

// WHY: depois do status enviado, a falha de escrita é do cliente que foi
// embora; não há o que responder.
func writeCheckJSON(w http.ResponseWriter, status int, body any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(body)
}

func requestIDFor(r *http.Request) string {
	if invocation, ok := lambdacontext.FromContext(r.Context()); ok && invocation.AwsRequestID != "" {
		return invocation.AwsRequestID
	}
	return rand.Text()
}
