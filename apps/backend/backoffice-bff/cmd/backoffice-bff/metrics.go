package main

import (
	"encoding/json"
	"io"
	"sync"
	"time"
)

// NOTE: as métricas saem em linhas do Embedded Metric Format (EMF) da
// CloudWatch no stdout, ao lado do log; a CloudWatch Logs extrai as métricas
// da linha, sem SDK nem chamada à API.
const (
	metricsNamespace     = "ProcessPlatform"
	metricsService       = "backoffice-bff"
	serviceDimension     = "Service"
	applicationDimension = "Application"
)

type metricUnit string

const (
	unitCount        metricUnit = "Count"
	unitMilliseconds metricUnit = "Milliseconds"
	unitNone         metricUnit = "None"
)

type metric struct {
	name  string
	unit  metricUnit
	value float64
}

// dimension é uma dimensão além do Service; o valor precisa ser de um conjunto
// pequeno e fixo, porque cada combinação vira uma série na CloudWatch.
type dimension struct {
	name  string
	value string
}

// metricsWriter escreve uma linha EMF por medição, numa escrita só.
//
// WHY: a linha não passa pelo slog, cujo formatAttr redige a chave fora da
// lista de permissão e renomeia campos da raiz; a CloudWatch precisa do bloco
// _aws intacto. Por isso a linha só leva números, nomes fixos e ids já
// validados, nunca corpo, token nem segredo.
type metricsWriter struct {
	mu      sync.Mutex
	out     io.Writer
	service string
	now     func() time.Time
}

func newMetricsWriter(out io.Writer, service string) *metricsWriter {
	return &metricsWriter{out: out, service: service, now: time.Now}
}

type emfMetadata struct {
	Timestamp         int64          `json:"Timestamp"`
	CloudWatchMetrics []emfDirective `json:"CloudWatchMetrics"`
}

type emfDirective struct {
	Namespace  string      `json:"Namespace"`
	Dimensions [][]string  `json:"Dimensions"`
	Metrics    []emfMetric `json:"Metrics"`
}

type emfMetric struct {
	Name string     `json:"Name"`
	Unit metricUnit `json:"Unit"`
}

// emit escreve as métricas com a dimensão Service e as dimensões recebidas. As
// propriedades ficam na linha como campos de log, sem virar dimensão; nenhuma
// delas encobre uma métrica ou uma dimensão de mesmo nome.
//
// NOTE: cada métrica sai em dois conjuntos de dimensões, com e sem Application,
// como nos serviços Java (`MetricLines`, em `packages/outbox`): a mesma consulta
// separa as aplicações de qualquer serviço. Aqui o serviço tem uma aplicação só,
// com o nome dele.
//
// WHY: a falha de escrita no stdout não tem a quem ser contada; a medição se
// perde e o serviço segue. Texto e inteiro sempre viram JSON; o erro do
// Marshal não acontece.
func (m *metricsWriter) emit(dimensions []dimension, metrics []metric, properties map[string]string) {
	line := make(map[string]any, len(properties)+len(dimensions)+len(metrics)+3)
	for name, value := range properties {
		line[name] = value
	}
	byService := []string{serviceDimension}
	byApplication := []string{serviceDimension, applicationDimension}
	line[serviceDimension] = m.service
	line[applicationDimension] = m.service
	for _, extra := range dimensions {
		byService = append(byService, extra.name)
		byApplication = append(byApplication, extra.name)
		line[extra.name] = extra.value
	}
	directive := emfDirective{Namespace: metricsNamespace, Dimensions: [][]string{byService, byApplication}}
	for _, measured := range metrics {
		directive.Metrics = append(directive.Metrics, emfMetric{Name: measured.name, Unit: measured.unit})
		line[measured.name] = measured.value
	}
	line["_aws"] = emfMetadata{Timestamp: m.now().UnixMilli(), CloudWatchMetrics: []emfDirective{directive}}
	encoded, _ := json.Marshal(line)

	m.mu.Lock()
	defer m.mu.Unlock()
	_, _ = m.out.Write(append(encoded, '\n'))
}
