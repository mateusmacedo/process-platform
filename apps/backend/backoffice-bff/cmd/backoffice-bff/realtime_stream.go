package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log/slog"
	"net/http"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

// WHY: o ciclo curto dá ao painel o aviso em segundos; cada conexão consulta
// os donos dela a cada ciclo (ADR 0045).
const pollInterval = 2 * time.Second

// WHY: o proxy do Next corta o fluxo parado em 30 s e o ALB fecha a conexão
// ociosa em 60 s; o comentário de manutenção sai bem antes dos dois.
const keepaliveInterval = 15 * time.Second

// WHY: o access token vale 60 minutos; o prazo máximo, bem abaixo disso, faz a
// reconexão conferir e renovar a sessão antes de o token vencer no meio do
// fluxo.
const realtimeMaxAge = 10 * time.Minute

// WHY: o WriteTimeout do servidor cortaria o fluxo; o prazo é renovado a cada
// escrita, e um cliente que parou de ler não prende a conexão por mais que
// isso.
const streamWriteTimeout = 10 * time.Second

// NOTE: o tempo que o EventSource espera para reconectar quando o fluxo
// termina.
const retryFrame = "retry: 3000\n\n"

const keepaliveFrame = ": keepalive\n\n"

var errRealtimeMaxAge = errors.New("o canal atingiu o prazo máximo")

// streamEnd é o motivo do fim do fluxo, para o log.
type streamEnd string

const (
	endMaxAge               streamEnd = "max_age"
	endClientGone           streamEnd = "client_gone"
	endSessionExpired       streamEnd = "session_expired"
	endOwnerUnavailable     streamEnd = "owner_unavailable"
	endStreamingUnsupported streamEnd = "streaming_unsupported"
)

// eventStream escreve o fluxo de Server-Sent Events de uma conexão.
//
// NOTE: o ResponseController alcança o ResponseWriter do servidor através dos
// invólucros do router, que expõem Unwrap.
type eventStream struct {
	w          http.ResponseWriter
	controller *http.ResponseController
	events     int
}

// WHY: sem no-transform, o rewrite do Next comprime a resposta e o painel não
// recebe nada até o fim; o X-Accel-Buffering desliga o buffer de um proxy
// nginx no caminho.
func newEventStream(w http.ResponseWriter) *eventStream {
	header := w.Header()
	header.Set("Content-Type", "text/event-stream")
	header.Set("Cache-Control", "no-cache, no-transform")
	header.Set("X-Accel-Buffering", "no")
	w.WriteHeader(http.StatusOK)
	return &eventStream{w: w, controller: http.NewResponseController(w)}
}

// follow escreve a abertura e repete o ciclo até o fluxo terminar: o prazo
// máximo, o cliente que saiu, a sessão vencida ou um dono fora do ar.
func (s *eventStream) follow(ctx context.Context, watch *core.Watch, start streamStart) streamEnd {
	if err := s.announce(ctx, start.opening, retryFrame); err != nil {
		return endOfWrite(err)
	}
	poll := time.NewTimer(delayAfter(start.opening))
	defer poll.Stop()
	keepalive := time.NewTicker(keepaliveInterval)
	defer keepalive.Stop()
	for {
		select {
		case <-ctx.Done():
			return endOfContext(ctx)
		case <-keepalive.C:
			if err := s.send([]byte(keepaliveFrame)); err != nil {
				return endOfWrite(err)
			}
		case <-poll.C:
			round, err := watch.Next(ctx, start.accessToken)
			if end, done := s.deliver(ctx, round, err); done {
				return end
			}
			poll.Reset(delayAfter(round))
		}
	}
}

// deliver escreve os avisos da rodada e diz se o fluxo termina com ela.
func (s *eventStream) deliver(ctx context.Context, round core.Round, roundErr error) (streamEnd, bool) {
	if err := s.announce(ctx, round, ""); err != nil {
		return endOfWrite(err), true
	}
	switch {
	case ctx.Err() != nil:
		return endOfContext(ctx), true
	case errors.Is(roundErr, core.ErrUnauthenticated):
		return endSessionExpired, true
	case roundErr != nil:
		slog.WarnContext(ctx, "realtime_owner_unavailable", "error", roundErr)
		return endOwnerUnavailable, true
	}
	return "", false
}

// announce escreve, numa escrita só, o prefixo e os avisos da rodada; a
// abertura usa o prefixo para o retry sair junto do ready.
func (s *eventStream) announce(ctx context.Context, round core.Round, prefix string) error {
	logRoundDecisions(ctx, round)
	frames := append([]byte(prefix), framesOf(round.Notices)...)
	if len(frames) == 0 {
		return nil
	}
	if err := s.send(frames); err != nil {
		return err
	}
	s.events += countEvents(round.Notices)
	return nil
}

func logRoundDecisions(ctx context.Context, round core.Round) {
	for _, owner := range round.Forbidden {
		slog.InfoContext(ctx, "realtime_owner_forbidden", "owner", string(owner))
	}
	for _, notice := range round.Notices {
		if notice.Kind == core.NoticeReset {
			slog.InfoContext(ctx, "realtime_cursor_expired", "owner", string(notice.Owner))
		}
	}
}

func (s *eventStream) send(frames []byte) error {
	if err := s.extendWriteDeadline(); err != nil {
		return err
	}
	if _, err := s.w.Write(frames); err != nil {
		return err
	}
	return s.controller.Flush()
}

// NOTE: o adaptador da Lambda e o gravador dos testes não têm prazo de
// escrita; sem suporte, a escrita segue sem ele.
func (s *eventStream) extendWriteDeadline() error {
	err := s.controller.SetWriteDeadline(time.Now().Add(streamWriteTimeout))
	if errors.Is(err, http.ErrNotSupported) {
		return nil
	}
	return err
}

// WHY: o fim da resposta (o último pedaço do chunked) sai depois do handler;
// sem prazo novo, ele sairia com o da última escrita, talvez vencido, e a
// conexão cairia em vez de fechar limpa. A falha aqui é a de um cliente que já
// saiu, e não há o que fazer com ela.
func (s *eventStream) finish() {
	_ = s.extendWriteDeadline()
}

func delayAfter(round core.Round) time.Duration {
	if round.MoreNow {
		return 0
	}
	return pollInterval
}

// NOTE: o Flush sem suporte é o modo Lambda, que não transmite em fluxo; lá a
// rota nem chega, porque o API Gateway não a declara.
func endOfWrite(err error) streamEnd {
	if errors.Is(err, http.ErrNotSupported) {
		return endStreamingUnsupported
	}
	return endClientGone
}

func endOfContext(ctx context.Context) streamEnd {
	if errors.Is(context.Cause(ctx), errRealtimeMaxAge) {
		return endMaxAge
	}
	return endClientGone
}

func countEvents(notices []core.Notice) int {
	events := 0
	for _, notice := range notices {
		if notice.Kind != core.NoticeProgress {
			events++
		}
	}
	return events
}

// framesOf escreve os avisos no formato do SSE. NoticeProgress vira um bloco
// só com o id: pela especificação, ele move o Last-Event-ID do EventSource sem
// disparar evento.
func framesOf(notices []core.Notice) []byte {
	var frames bytes.Buffer
	for _, notice := range notices {
		resumeAt := encodeResumePoint(notice.ResumeAt)
		switch notice.Kind {
		case core.NoticeReady:
			fmt.Fprintf(&frames, "event: ready\nid: %s\ndata: {}\n\n", resumeAt)
		case core.NoticeChange:
			fmt.Fprintf(&frames, "event: change\nid: %s\ndata: %s\n\n", resumeAt, changeData(notice.Change))
		case core.NoticeReset:
			fmt.Fprintf(&frames, "event: reset\nid: %s\ndata: {}\n\n", resumeAt)
		case core.NoticeProgress:
			fmt.Fprintf(&frames, "id: %s\n\n", resumeAt)
		}
	}
	return frames.Bytes()
}

type changeEvent struct {
	Resource changedResource `json:"resource"`
	Scope    changeScope     `json:"scope"`
}

type changedResource struct {
	Type     string `json:"type"`
	ID       string `json:"id"`
	Revision int64  `json:"revision"`
}

type changeScope struct {
	BoardID string `json:"boardId,omitempty"`
	CardID  string `json:"cardId,omitempty"`
	RunID   string `json:"runId,omitempty"`
	TaskID  string `json:"taskId,omitempty"`
}

// NOTE: o JSON sai numa linha só, com as quebras de linha de um texto
// escapadas, e não quebra o quadro do SSE. Texto e inteiro sempre viram JSON; o
// erro do Marshal não acontece.
func changeData(change core.Change) []byte {
	data, _ := json.Marshal(changeEvent{
		Resource: changedResource{Type: change.Resource.Type, ID: change.Resource.ID, Revision: change.Resource.Revision},
		Scope: changeScope{
			BoardID: change.Scope.BoardID,
			CardID:  change.Scope.CardID,
			RunID:   change.Scope.RunID,
			TaskID:  change.Scope.TaskID,
		},
	})
	return data
}
