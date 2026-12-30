package main

import (
	"context"
	"sync/atomic"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

// Nomes das métricas do canal de tempo real (ADR 0045, exceção, itens 3 e 4).
const (
	metricConnectionsOpened  = "RealtimeConnectionsOpened"
	metricOpenConnections    = "RealtimeOpenConnections"
	metricConnectionDuration = "RealtimeConnectionDuration"
	metricOwnerQueries       = "RealtimeOwnerQueries"
	metricEventsSent         = "RealtimeEventsSent"
)

// realtimeMeter mede o canal: as conexões abertas no processo e, por conexão,
// a duração, as consultas aos donos e os eventos enviados.
//
// WHY: a capacidade do canal é o limite de conexões por tarefa (ADR 0045); o
// RealtimeOpenConnections, com a estatística Maximum, mede isso por processo,
// e as consultas por conexão medem o custo de cada pessoa conectada.
type realtimeMeter struct {
	metrics *metricsWriter
	open    *atomic.Int64
}

func newRealtimeMeter(metrics *metricsWriter) realtimeMeter {
	return realtimeMeter{metrics: metrics, open: &atomic.Int64{}}
}

// realtimeConnection é a medição de uma conexão aberta.
type realtimeConnection struct {
	meter       realtimeMeter
	openedAt    time.Time
	requestID   string
	workspaceID string
	queries     *atomic.Int64
}

// opened conta a conexão que passou da abertura; queries é o contador que as
// consultas da conexão aos donos somam.
func (m realtimeMeter) opened(ctx context.Context, workspaceID string, queries *atomic.Int64) realtimeConnection {
	connection := realtimeConnection{
		meter:       m,
		openedAt:    time.Now(),
		requestID:   requestIDFrom(ctx),
		workspaceID: workspaceID,
		queries:     queries,
	}
	m.metrics.emit(nil, []metric{
		{name: metricConnectionsOpened, unit: unitCount, value: 1},
		{name: metricOpenConnections, unit: unitCount, value: float64(m.open.Add(1))},
	}, connection.properties())
	return connection
}

// closed mede a conexão que terminou, com o motivo do fim como propriedade.
func (c realtimeConnection) closed(reason streamEnd, events int) {
	properties := c.properties()
	properties["reason"] = string(reason)
	c.meter.metrics.emit(nil, []metric{
		{name: metricConnectionDuration, unit: unitMilliseconds, value: float64(time.Since(c.openedAt).Milliseconds())},
		{name: metricOwnerQueries, unit: unitCount, value: float64(c.queries.Load())},
		{name: metricEventsSent, unit: unitCount, value: float64(events)},
		{name: metricOpenConnections, unit: unitCount, value: float64(c.meter.open.Add(-1))},
	}, properties)
}

// NOTE: o requestId liga a linha ao log do pedido; o workspaceId já passou
// pela validação dos parâmetros do canal.
func (c realtimeConnection) properties() map[string]string {
	return map[string]string{"requestId": c.requestID, "workspaceId": c.workspaceID}
}

// countingChangeLog soma no contador da conexão cada consulta a um dono,
// inclusive a repetição sem cursor depois do 410.
type countingChangeLog struct {
	next    core.ChangeLog
	queries *atomic.Int64
}

func (c countingChangeLog) ChangesAfter(ctx context.Context, accessToken, workspaceID, after string) (core.ChangePage, error) {
	c.queries.Add(1)
	return c.next.ChangesAfter(ctx, accessToken, workspaceID, after)
}

// countingQueries embrulha o registro de cada dono para uma conexão.
func countingQueries(logs map[core.ChangeOwner]core.ChangeLog, queries *atomic.Int64) map[core.ChangeOwner]core.ChangeLog {
	counted := make(map[core.ChangeOwner]core.ChangeLog, len(logs))
	for owner, changeLog := range logs {
		counted[owner] = countingChangeLog{next: changeLog, queries: queries}
	}
	return counted
}
