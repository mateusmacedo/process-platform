package main

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"slices"
	"strconv"
	"strings"
	"time"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/machineauth"
)

// WHY: o lote leva até 500 itens, e o JSON pode escapar cada caractere do
// valor; o teto fica abaixo do limite de corpo da Lambda.
const maxBatchBody = 2 * 1024 * 1024

const resultOK = "ok"

// Nomes das métricas do lote; o workspace e o desfecho vão como propriedades.
const (
	metricBatchDuration    = "FieldCheckBatchDuration"
	metricBatchFailures    = "FieldCheckBatchFailures"
	metricBatchAccepted    = "FieldCheckBatchAccepted"
	metricBatchRefused     = "FieldCheckBatchRefused"
	metricBatchUnavailable = "FieldCheckBatchUnavailable"
)

type batchChecker interface {
	CheckBatch(ctx context.Context, batch core.CheckBatch) (core.BatchOutcome, error)
}

type batchBody struct {
	PersonID string            `json:"personId"`
	Purpose  core.CheckPurpose `json:"purpose"`
	Items    []batchItemBody   `json:"items"`
}

type batchItemBody struct {
	ConnectionID string `json:"connectionId"`
	Path         string `json:"path"`
	Value        string `json:"value"`
}

type batchResponse struct {
	Results []checkResponse `json:"results"`
}

type batchReport struct {
	requestID string
	caller    machineauth.Caller
	batch     core.CheckBatch
	outcome   core.BatchOutcome
	err       error
	elapsed   time.Duration
}

// serveBatch confere vários valores num pedido, com um resultado por item na
// ordem em que vieram.
func (h checkHandler) serveBatch(w http.ResponseWriter, r *http.Request) {
	started := time.Now()
	requestID := requestIDFor(r)
	ctx, cancel := context.WithTimeout(r.Context(), checkDeadline)
	defer cancel()

	caller, failure, failed := h.authorize(ctx, r)
	if failed {
		h.deny(ctx, w, requestID, failure)
		return
	}
	batch, err := readCheckBatch(w, r)
	if err != nil {
		h.deny(ctx, w, requestID, failureInvalid)
		return
	}
	outcome, err := h.batches.CheckBatch(ctx, batch)
	h.recordBatch(ctx, batchReport{requestID: requestID, caller: caller, batch: batch, outcome: outcome, err: err, elapsed: time.Since(started)})
	if err != nil {
		writeCheckFailure(w, requestID, batchFailureFor(err))
		return
	}
	response := batchResponse{Results: make([]checkResponse, len(outcome.Items))}
	for index, item := range outcome.Items {
		response.Results[index] = checkResponse{Result: item.Verdict}
	}
	writeCheckJSON(w, http.StatusOK, response)
}

func readCheckBatch(w http.ResponseWriter, r *http.Request) (core.CheckBatch, error) {
	var body batchBody
	if err := json.NewDecoder(http.MaxBytesReader(w, r.Body, maxBatchBody)).Decode(&body); err != nil {
		return core.CheckBatch{}, err
	}
	batch := core.CheckBatch{
		WorkspaceID: r.PathValue("workspaceId"),
		PersonID:    body.PersonID,
		Purpose:     body.Purpose,
		Items:       make([]core.CheckItem, len(body.Items)),
	}
	for index, item := range body.Items {
		batch.Items[index] = core.CheckItem(item)
	}
	return batch, nil
}

func batchFailureFor(err error) checkFailure {
	var tooMany *core.TooManyValuesError
	if errors.As(err, &tooMany) {
		return checkFailure{
			status:  http.StatusBadRequest,
			code:    "too_many_checked_values",
			message: fmt.Sprintf("O pedido tem %d valores distintos a conferir; o limite é %d", tooMany.Count, tooMany.Limit),
		}
	}
	return checkFailureFor(err)
}

// recordBatch deixa uma linha e uma medida por lote, com as contagens por
// valor distinto. Nenhuma leva valor, caminho nem segredo.
func (h checkHandler) recordBatch(ctx context.Context, report batchReport) {
	result := resultOK
	if report.err != nil {
		result = batchFailureFor(report.err).code
	}
	counts := map[core.Verdict]int{}
	for _, outcome := range report.outcome.Distinct {
		counts[outcome.Verdict]++
	}
	h.logger.InfoContext(ctx, "field_check_batch",
		"requestId", report.requestID,
		"caller", string(report.caller),
		"workspaceId", report.batch.WorkspaceID,
		"connectionId", connectionsOf(report),
		"personId", report.batch.PersonID,
		"purpose", report.batch.Purpose,
		"cells", len(report.batch.Items),
		"distinct", len(report.outcome.Distinct),
		"accepted", counts[core.VerdictAccepted],
		"refused", counts[core.VerdictRefused],
		"unavailable", counts[core.VerdictUnavailable],
		"codes", codesOf(report.outcome),
		"result", result,
		"durationMs", report.elapsed.Milliseconds(),
	)
	h.measureBatch(report, result, counts)
}

// WHY: o pedido inválido pode trazer qualquer texto no lugar dos ids, e a linha
// EMF não passa pela redação do logger.
func (h checkHandler) measureBatch(report batchReport, result string, counts map[core.Verdict]int) {
	if errors.Is(report.err, core.ErrInvalidCheck) {
		return
	}
	failures := int64(0)
	if report.err != nil {
		failures = 1
	}
	h.metrics.emit(nil, []metric{
		{name: metricBatchDuration, unit: unitMilliseconds, value: report.elapsed.Milliseconds()},
		{name: metricBatchFailures, unit: unitCount, value: failures},
		{name: metricBatchAccepted, unit: unitCount, value: int64(counts[core.VerdictAccepted])},
		{name: metricBatchRefused, unit: unitCount, value: int64(counts[core.VerdictRefused])},
		{name: metricBatchUnavailable, unit: unitCount, value: int64(counts[core.VerdictUnavailable])},
	}, map[string]string{"workspaceId": report.batch.WorkspaceID, "result": result})
}

// connectionsOf lista as conexões do lote; sem o lote validado, nenhuma.
func connectionsOf(report batchReport) string {
	if report.err != nil {
		return ""
	}
	var ids []string
	for _, item := range report.batch.Items {
		if !slices.Contains(ids, item.ConnectionID) {
			ids = append(ids, item.ConnectionID)
		}
	}
	return strings.Join(ids, ",")
}

// codesOf resume os passos que falharam, como "call_failed=2".
func codesOf(outcome core.BatchOutcome) string {
	counts := map[string]int{}
	for _, value := range outcome.Distinct {
		if value.Code != "" {
			counts[value.Code]++
		}
	}
	if outcome.ReleaseFailures > 0 {
		counts[core.CheckReleaseFailed] = outcome.ReleaseFailures
	}
	codes := make([]string, 0, len(counts))
	for code, count := range counts {
		codes = append(codes, code+"="+strconv.Itoa(count))
	}
	slices.Sort(codes)
	return strings.Join(codes, ",")
}
