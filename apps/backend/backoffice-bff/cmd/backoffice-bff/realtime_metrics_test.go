package main

import (
	"bytes"
	"net/http"
	"net/http/httptest"
	"slices"
	"sync/atomic"
	"testing"
	"testing/synctest"
	"time"
)

func TestRealtimeStreamMedeAConexaoDaAberturaAoFim(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		var metrics bytes.Buffer
		owners := newRealtimeOwners()
		request := streamRequest(boardStream)
		request.Header.Set("X-Request-Id", "req-9")
		stream := openStream(measuredRealtimeRouter(&stubProvider{}, owners, &metrics), request)
		owners.board.record(cardOfBoard("b-1", "c-1", 1))

		waitFor(pollInterval)
		waitFor(time.Second)
		stream.disconnect()

		lines := emfLines(t, &metrics)
		if len(lines) != 2 {
			t.Fatalf("esperava uma linha na abertura e uma no fim: %d", len(lines))
		}
		if len(owners.board.asked()) != 2 || len(stream.events("ready")) != 1 || len(stream.events("change")) != 1 {
			t.Fatalf("o cenário é a abertura e um ciclo com uma mudança: %d consultas", len(owners.board.asked()))
		}
		assertOpenedLine(t, lines[0])
		assertClosedLine(t, lines[1])
		assertLinesContext(t, lines)
	})
}

func assertOpenedLine(t *testing.T, opened emfLine) {
	t.Helper()
	if !slices.Equal(opened.metricNames(), []string{metricConnectionsOpened, metricOpenConnections}) ||
		opened.value(metricConnectionsOpened) != float64(1) || opened.value(metricOpenConnections) != float64(1) {
		t.Fatalf("linha da abertura inesperada: %v", opened.root)
	}
}

func assertClosedLine(t *testing.T, closed emfLine) {
	t.Helper()
	wantClosed := []string{metricConnectionDuration, metricOwnerQueries, metricEventsSent, metricOpenConnections}
	if !slices.Equal(closed.metricNames(), wantClosed) {
		t.Fatalf("métricas do fim inesperadas: %v", closed.metricNames())
	}
	wantValues := map[string]float64{
		metricConnectionDuration: 3000,
		metricOwnerQueries:       2,
		metricEventsSent:         2,
		metricOpenConnections:    0,
	}
	for name, want := range wantValues {
		if closed.value(name) != want {
			t.Errorf("%s = %v, esperava %v", name, closed.value(name), want)
		}
	}
	if closed.value("reason") != string(endClientGone) {
		t.Fatalf("o fim deveria levar o motivo: %v", closed.root)
	}
}

func assertLinesContext(t *testing.T, lines []emfLine) {
	t.Helper()
	for _, line := range lines {
		if line.value("Service") != "backoffice-bff" || line.value("requestId") != "req-9" || line.value("workspaceId") != "ws-1" {
			t.Fatalf("a linha deveria levar o serviço, o requestId e o workspace: %v", line.root)
		}
	}
}

func TestRealtimeStreamContaAsConexoesAbertasNoProcesso(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		var metrics bytes.Buffer
		router := measuredRealtimeRouter(&stubProvider{}, newRealtimeOwners(), &metrics)
		first := openStream(router, streamRequest(boardStream))
		second := openStream(router, streamRequest(boardStream))

		first.disconnect()
		second.disconnect()

		var open []any
		for _, line := range emfLines(t, &metrics) {
			open = append(open, line.value(metricOpenConnections))
		}
		if !slices.Equal(open, []any{float64(1), float64(2), float64(1), float64(0)}) {
			t.Fatalf("conexões abertas em cada linha: %v", open)
		}
	})
}

func TestRealtimeStreamSemAberturaNaoMedeConexao(t *testing.T) {
	var metrics bytes.Buffer
	router := measuredRealtimeRouter(&stubProvider{}, newRealtimeOwners(), &metrics)

	router.ServeHTTP(httptest.NewRecorder(), httptest.NewRequest(http.MethodGet, realtimeStreamPath+"?"+boardStream, nil))
	router.ServeHTTP(httptest.NewRecorder(), streamRequest("workspaceId=ws-1&resource=quadro:b-1"))

	if metrics.Len() != 0 {
		t.Fatalf("pedido recusado antes da abertura não é conexão: %q", metrics.String())
	}
}

func TestCountingQueriesSomaAsConsultasDeTodosOsDonos(t *testing.T) {
	owners := newRealtimeOwners()
	var queries atomic.Int64
	counted := countingQueries(owners.logs(), &queries)

	for owner, changeLog := range counted {
		if _, err := changeLog.ChangesAfter(t.Context(), "token", "ws-1", ""); err != nil {
			t.Fatalf("consulta ao %s: %v", owner, err)
		}
	}

	asked := len(owners.board.asked()) + len(owners.run.asked()) + len(owners.task.asked()) + len(owners.assistance.asked())
	if queries.Load() != 4 || asked != 4 {
		t.Fatalf("esperava 4 consultas contadas e repassadas, contadas %d", queries.Load())
	}
}
