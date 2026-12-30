package gotracing

import (
	"context"
	"errors"
	"fmt"

	sdktrace "go.opentelemetry.io/otel/sdk/trace"
)

type cleaningExporter struct {
	sdktrace.SpanExporter
}

// Cleaned envolve o exportador, que passa a receber só spans limpos.
func Cleaned(exporter sdktrace.SpanExporter) sdktrace.SpanExporter {
	return cleaningExporter{exporter}
}

// ExportSpans limpa o lote e o entrega ao exportador.
//
// WHY: o span cuja limpeza falha é descartado, e nunca sai como chegou; o erro
// devolvido vai ao tratador do SDK uma vez por lote, só com a contagem.
func (e cleaningExporter) ExportSpans(ctx context.Context, spans []sdktrace.ReadOnlySpan) error {
	cleaned := make([]sdktrace.ReadOnlySpan, 0, len(spans))
	for _, span := range spans {
		if safe, ok := tryClean(span); ok {
			cleaned = append(cleaned, safe)
		}
	}
	var dropped error
	if count := len(spans) - len(cleaned); count > 0 {
		dropped = fmt.Errorf("a limpeza falhou e descartou %d span(s)", count)
	}
	if dropped != nil && len(cleaned) == 0 {
		return dropped
	}
	return errors.Join(e.SpanExporter.ExportSpans(ctx, cleaned), dropped)
}

// WHY: o panic de um span não derruba a goroutine do envio em lote; o valor
// dele é descartado porque pode citar o conteúdo do span.
func tryClean(span sdktrace.ReadOnlySpan) (safe sdktrace.ReadOnlySpan, ok bool) {
	defer func() {
		if recover() != nil {
			safe, ok = nil, false
		}
	}()
	return clean(span), true
}
