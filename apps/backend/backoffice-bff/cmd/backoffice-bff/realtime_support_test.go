package main

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"net/http/httptest"
	"slices"
	"strconv"
	"strings"
	"sync"
	"testing"
	"testing/synctest"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

var errOwnerDown = errors.New("detalhe interno do dono")

type changeQuery struct {
	accessToken string
	workspaceID string
	after       string
}

// fakeChangeLog guarda o registro de um dono em memória; o cursor é a posição
// no registro, em texto.
type fakeChangeLog struct {
	mu       sync.Mutex
	changes  []core.Change
	pageSize int
	failure  func(accessToken, after string) error
	queries  []changeQuery
}

func (f *fakeChangeLog) ChangesAfter(_ context.Context, accessToken, workspaceID, after string) (core.ChangePage, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.queries = append(f.queries, changeQuery{accessToken: accessToken, workspaceID: workspaceID, after: after})
	if f.failure != nil {
		if err := f.failure(accessToken, after); err != nil {
			return core.ChangePage{}, err
		}
	}
	end := len(f.changes)
	if after == "" {
		return core.ChangePage{Cursor: strconv.Itoa(end)}, nil
	}
	start, err := strconv.Atoi(after)
	if err != nil || start > end {
		return core.ChangePage{}, core.ErrChangesCursorExpired
	}
	if f.pageSize > 0 && start+f.pageSize < end {
		end = start + f.pageSize
	}
	return core.ChangePage{Changes: slices.Clone(f.changes[start:end]), Cursor: strconv.Itoa(end), HasMore: end < len(f.changes)}, nil
}

func (f *fakeChangeLog) record(changes ...core.Change) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.changes = append(f.changes, changes...)
}

func (f *fakeChangeLog) failWith(failure func(accessToken, after string) error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.failure = failure
}

func (f *fakeChangeLog) asked() []changeQuery {
	f.mu.Lock()
	defer f.mu.Unlock()
	return slices.Clone(f.queries)
}

func failingAlways(err error) func(string, string) error {
	return func(string, string) error { return err }
}

type realtimeOwners struct {
	board      *fakeChangeLog
	run        *fakeChangeLog
	task       *fakeChangeLog
	assistance *fakeChangeLog
}

func newRealtimeOwners() realtimeOwners {
	return realtimeOwners{board: &fakeChangeLog{}, run: &fakeChangeLog{}, task: &fakeChangeLog{}, assistance: &fakeChangeLog{}}
}

func (o realtimeOwners) logs() map[core.ChangeOwner]core.ChangeLog {
	return map[core.ChangeOwner]core.ChangeLog{core.OwnerBoard: o.board, core.OwnerRun: o.run, core.OwnerTask: o.task, core.OwnerAssistance: o.assistance}
}

func realtimeRouter(provider sessionStub, owners realtimeOwners) http.Handler {
	return measuredRealtimeRouter(provider, owners, io.Discard)
}

// measuredRealtimeRouter é o router do canal com as linhas EMF escritas em
// metricsOut.
func measuredRealtimeRouter(provider sessionStub, owners realtimeOwners, metricsOut io.Writer) http.Handler {
	protection, err := crossOriginProtection(panelURL)
	if err != nil {
		panic(err)
	}
	sessions := core.NewSessions(provider, provider, &stubAuthorizations{})
	return newRouter(authHandlers{sessions: sessions}, protection,
		realtimeChannel(sessions, cookies{}, owners.logs(), newMetricsWriter(metricsOut, metricsService)))
}

const boardStream = "workspaceId=ws-1&resource=board:b-1"

func streamRequest(query string) *http.Request {
	return signedIn(httptest.NewRequest(http.MethodGet, realtimeStreamPath+"?"+query, nil))
}

func resumingFrom(request *http.Request, lastEventID string) *http.Request {
	request.Header.Set("Last-Event-ID", lastEventID)
	return request
}

func cardOfBoard(boardID, cardID string, revision int64) core.Change {
	return core.Change{
		Resource: core.ChangedResource{Type: "card", ID: cardID, Revision: revision},
		Scope:    core.ChangeScope{BoardID: boardID, CardID: cardID},
	}
}

// streamRecorder é o ResponseWriter de um fluxo em andamento: guarda o que foi
// escrito e aceita o Flush e o prazo de escrita, como o do servidor.
type streamRecorder struct {
	mu       sync.Mutex
	header   http.Header
	status   int
	body     bytes.Buffer
	deadline time.Time
	broken   bool
}

func newStreamRecorder() *streamRecorder {
	return &streamRecorder{header: http.Header{}}
}

func (s *streamRecorder) Header() http.Header { return s.header }

func (s *streamRecorder) WriteHeader(status int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.status == 0 {
		s.status = status
	}
}

func (s *streamRecorder) Write(chunk []byte) (int, error) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if s.status == 0 {
		s.status = http.StatusOK
	}
	if s.broken {
		return 0, errors.New("broken pipe")
	}
	return s.body.Write(chunk)
}

func (s *streamRecorder) Flush() {}

func (s *streamRecorder) SetWriteDeadline(deadline time.Time) error {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.deadline = deadline
	return nil
}

func (s *streamRecorder) breakPipe() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.broken = true
}

func (s *streamRecorder) writeDeadline() time.Time {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.deadline
}

func (s *streamRecorder) frames() []sseFrame {
	s.mu.Lock()
	defer s.mu.Unlock()
	return sseFrames(s.body.String())
}

type sseFrame struct {
	event   string
	id      string
	data    string
	comment string
	retry   string
}

func sseFrames(body string) []sseFrame {
	var frames []sseFrame
	for block := range strings.SplitSeq(body, "\n\n") {
		if block == "" {
			continue
		}
		var frame sseFrame
		for line := range strings.SplitSeq(block, "\n") {
			field, value, _ := strings.Cut(line, ": ")
			switch field {
			case "":
				frame.comment = value
			case "event":
				frame.event = value
			case "id":
				frame.id = value
			case "data":
				frame.data = value
			case "retry":
				frame.retry = value
			}
		}
		frames = append(frames, frame)
	}
	return frames
}

// liveStream é um fluxo aberto dentro da bolha do synctest.
type liveStream struct {
	recorder *streamRecorder
	cancel   context.CancelFunc
	done     chan struct{}
}

func openStream(router http.Handler, request *http.Request) *liveStream {
	ctx, cancel := context.WithCancel(context.Background())
	stream := &liveStream{recorder: newStreamRecorder(), cancel: cancel, done: make(chan struct{})}
	go func() {
		defer close(stream.done)
		router.ServeHTTP(stream.recorder, request.WithContext(ctx))
	}()
	synctest.Wait()
	return stream
}

func (s *liveStream) ended() bool {
	select {
	case <-s.done:
		return true
	default:
		return false
	}
}

func (s *liveStream) disconnect() {
	s.cancel()
	<-s.done
}

func (s *liveStream) events(name string) []sseFrame {
	var events []sseFrame
	for _, frame := range s.recorder.frames() {
		if frame.event == name {
			events = append(events, frame)
		}
	}
	return events
}

func (s *liveStream) comments() int {
	comments := 0
	for _, frame := range s.recorder.frames() {
		if frame.comment != "" {
			comments++
		}
	}
	return comments
}

func waitFor(duration time.Duration) {
	time.Sleep(duration)
	synctest.Wait()
}

func endReason(t *testing.T, output *bytes.Buffer) string {
	t.Helper()
	for _, line := range logLines(t, output) {
		if line["message"] == "realtime_stream_ended" {
			reason, _ := line["reason"].(string)
			return reason
		}
	}
	return ""
}

func loggedOwner(t *testing.T, output *bytes.Buffer, message string) string {
	t.Helper()
	for _, line := range logLines(t, output) {
		if line["message"] == message {
			owner, _ := line["owner"].(string)
			return owner
		}
	}
	return ""
}

func changeOf(t *testing.T, frame sseFrame) changeEvent {
	t.Helper()
	var event changeEvent
	if err := json.Unmarshal([]byte(frame.data), &event); err != nil {
		t.Fatalf("data do evento change não é JSON válido: %v", err)
	}
	return event
}
