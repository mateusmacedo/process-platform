package main

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"errors"
	"log/slog"
	"net"
	"net/http"
	"net/http/httptest"
	"reflect"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/service/sesv2"
	"go.temporal.io/sdk/converter"
	"go.temporal.io/sdk/testsuite"

	"apps/backend/activity-worker/internal/catalog"
	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/httpcall"
	"apps/backend/activity-worker/internal/outbound"
)

type memEffects struct {
	mu      sync.Mutex
	effects map[string]core.Effect
}

func (m *memEffects) Read(_ context.Context, key string) (core.Effect, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	return m.effects[key], nil
}

func (m *memEffects) MarkSent(_ context.Context, mark core.SentMark) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	current := m.effects[mark.Key]
	if current.State != core.EffectAbsent && !(current.State == core.EffectSent && mark.AllowResend) {
		return core.ErrEffectConflict
	}
	m.effects[mark.Key] = core.Effect{Key: mark.Key, State: core.EffectSent, SentAt: mark.At}
	return nil
}

func (m *memEffects) ClearSent(_ context.Context, key string) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	delete(m.effects, key)
	return nil
}

func (m *memEffects) MarkDone(_ context.Context, key string, result core.Result, at time.Time) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.effects[key] = core.Effect{Key: key, State: core.EffectDone, DoneAt: at, Result: result}
	return nil
}

type memSlots struct{}

func (memSlots) Acquire(_ context.Context, claim core.SlotClaim) (core.Lease, bool, error) {
	return core.Lease{Key: claim.Key, Holder: claim.Holder}, true, nil
}

func (memSlots) Renew(context.Context, core.Lease, time.Time) error { return nil }

func (memSlots) Release(context.Context, core.Lease) error { return nil }

type memRates struct{}

func (memRates) Take(context.Context, core.RateClaim) (bool, error) { return true, nil }

type noSecrets struct{}

func (noSecrets) ConnectionSecret(context.Context, string, string) (string, bool, error) {
	return "", false, nil
}

type unusedConnector struct{}

func (unusedConnector) Execute(context.Context, core.Request) (core.Result, error) {
	return core.Result{}, errors.New("conector fora do teste")
}

type fakeCatalog map[core.ActivityRef]core.ActivityType

func (c fakeCatalog) Find(ref core.ActivityRef) (core.ActivityType, bool) {
	activity, found := c[ref]
	return activity, found
}

func (c fakeCatalog) Refs() []core.ActivityRef {
	return []core.ActivityRef{emailSendV1, httpRequestV1, {Name: "report.build", Version: 1}}
}

type fakeEngine struct {
	startErr error
	started  bool
	stopped  bool
}

func (f *fakeEngine) Start() error {
	f.started = true
	return f.startErr
}

func (f *fakeEngine) Stop() {
	f.stopped = true
}

func TestStandardRefsFicaSoComOPerfilDaFila(t *testing.T) {
	activityCatalog := fakeCatalog{
		emailSendV1:                        {Ref: emailSendV1, Profile: standardProfile},
		httpRequestV1:                      {Ref: httpRequestV1, Profile: standardProfile},
		{Name: "report.build", Version: 1}: {Profile: "long"},
	}

	if refs := standardRefs(activityCatalog); !reflect.DeepEqual(refs, []core.ActivityRef{emailSendV1, httpRequestV1}) {
		t.Fatalf("standardRefs = %v", refs)
	}
}

func TestRunEngineIniciaEParaOWorkerNoCancelamento(t *testing.T) {
	engine := &fakeEngine{}

	err := runEngine(canceledContext(), engine, discardLogger())

	if err != nil || !engine.started || !engine.stopped {
		t.Fatalf("runEngine = %v, iniciou %v, parou %v", err, engine.started, engine.stopped)
	}
}

func TestRunEngineDevolveAFalhaDaPartida(t *testing.T) {
	engine := &fakeEngine{startErr: errors.New("fila inválida")}

	err := runEngine(context.Background(), engine, discardLogger())

	if !errors.Is(err, engine.startErr) || engine.stopped {
		t.Fatalf("runEngine = %v, parou %v", err, engine.stopped)
	}
}

func TestConnectorsCobremTodasAsVersoesDoCatalogoEmbutido(t *testing.T) {
	activityCatalog, err := catalog.Load()
	if err != nil {
		t.Fatalf("catalog.Load: %v", err)
	}

	runner, err := newRunner(config{tableName: "tabela", secretPrefix: "prefixo/"}, engineParts{catalog: activityCatalog, logger: discardLogger()})

	if err != nil || runner == nil {
		t.Fatalf("newRunner = %v, %v", runner, err)
	}
}

func TestNewAWSClientsCriaOsClientesSemRetentativaNoSES(t *testing.T) {
	t.Setenv("AWS_REGION", "us-east-1")

	clients, err := newAWSClients(context.Background(), nil)

	if err != nil || clients.dynamo == nil || clients.secrets == nil || clients.ses == nil {
		t.Fatalf("newAWSClients = %+v, %v", clients, err)
	}
	if attempts := clients.ses.Options().RetryMaxAttempts; attempts != 1 {
		t.Fatalf("RetryMaxAttempts = %d", attempts)
	}
	options := sesv2.Options{}
	withoutRetry(&options)
	if options.RetryMaxAttempts != 1 {
		t.Fatalf("withoutRetry = %d", options.RetryMaxAttempts)
	}
}

// endToEnd monta a atividade http.request.v1 com o caso de uso real, o conector
// HTTP e registro e vagas em memória, contra um servidor local liberado pela
// lista de destinos internos.
func endToEnd(t *testing.T, server *httptest.Server) (*activities, *bytes.Buffer) {
	t.Helper()
	activityCatalog, err := catalog.Load()
	if err != nil {
		t.Fatalf("catalog.Load: %v", err)
	}
	var out bytes.Buffer
	logger := newLogger(&out, slog.LevelInfo)
	allowlist := []string{server.Listener.Addr().String()}
	runner, err := core.NewRunner(core.RunnerDeps{
		Catalog: activityCatalog,
		Handlers: map[core.ActivityRef]core.ActivityHandler{
			httpRequestV1:   httpcall.New(outbound.New(noSecrets{}, outbound.Options{PrivateAllowlist: allowlist})),
			httpOperationV1: unusedConnector{},
			soapCallV1:      unusedConnector{},
			emailSendV1:     unusedConnector{},
		},
		Effects:     &memEffects{effects: map[string]core.Effect{}},
		Slots:       memSlots{},
		Rates:       memRates{},
		Monitor:     engineMonitor{logger: logger},
		Clock:       systemClock{},
		NewHolderID: func() string { return "h1" },
	})
	if err != nil {
		t.Fatalf("NewRunner: %v", err)
	}
	return &activities{runner: runner, refs: []core.ActivityRef{httpRequestV1}, logger: logger}, &out
}

func dropConnection(t *testing.T, w http.ResponseWriter) {
	t.Helper()
	conn, _, err := http.NewResponseController(w).Hijack()
	if err != nil {
		t.Errorf("hijack: %v", err)
		return
	}
	if err := conn.Close(); err != nil && !errors.Is(err, net.ErrClosed) {
		t.Errorf("close: %v", err)
	}
}

// idempotencyRecorder guarda o cabeçalho de idempotência de cada chamada que
// chega ao servidor de teste.
type idempotencyRecorder struct {
	mu   sync.Mutex
	keys []string
}

func (r *idempotencyRecorder) add(key string) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.keys = append(r.keys, key)
}

func (r *idempotencyRecorder) joined() string {
	r.mu.Lock()
	defer r.mu.Unlock()
	return strings.Join(r.keys, ",")
}

// recordingServer responde 201 com corpo, ou derruba a conexão em /perdida.
func recordingServer(t *testing.T, recorder *idempotencyRecorder) *httptest.Server {
	t.Helper()
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		recorder.add(r.Header.Get("Idempotency-Key"))
		if r.URL.Path == "/perdida" {
			dropConnection(t, w)
			return
		}
		w.WriteHeader(http.StatusCreated)
		if _, err := w.Write([]byte(`{"id":"p1"}`)); err != nil {
			t.Errorf("write: %v", err)
		}
	}))
	t.Cleanup(server.Close)
	return server
}

func runHTTPActivity(t *testing.T, server *httptest.Server, path, idempotency string) (converter.EncodedValue, string, error) {
	t.Helper()
	registered, out := endToEnd(t, server)
	var suite testsuite.WorkflowTestSuite
	env := suite.NewTestActivityEnvironment()
	registered.register(env)
	request := activityRequest(httpRequestV1)
	request.Connection.Destination = server.URL
	request.Connection.IdempotencyHeader = idempotency
	request.Input = map[string]any{"method": "POST", "path": path, "body": `{"n":1}`, "contentType": "application/json"}

	value, err := env.ExecuteActivity(httpRequestV1.TaskName(), request)
	return value, out.String(), err
}

func requireActivityFailure(t *testing.T, err error, wantType string) {
	t.Helper()
	appErr := requireApplicationError(t, err, wantType)
	if appErr.NonRetryable() != (wantType == errorTypeUncertain) {
		t.Fatalf("NonRetryable = %v", appErr.NonRetryable())
	}
}

func requireCreatedResult(t *testing.T, value converter.EncodedValue, log string, err error) {
	t.Helper()
	var result core.Result
	if err != nil || value.Get(&result) != nil {
		t.Fatalf("ExecuteActivity: %v; log %s", err, log)
	}
	if result.Output["status"] != float64(201) || result.Output["body"] != `{"id":"p1"}` || result.Effect.Summary != "HTTP 201" {
		t.Fatalf("resultado %+v", result)
	}
}

func requireHashedEffectKey(t *testing.T, sent string) {
	t.Helper()
	sum := sha256.Sum256([]byte("ws/run/act/1"))
	if !strings.Contains(sent, hex.EncodeToString(sum[:])) || strings.Contains(sent, "ws/run/act/1") {
		t.Fatalf("cabeçalho de idempotência sem o SHA-256 da chave do efeito, ou com a chave crua: %v", sent)
	}
}

func TestActivitiesHTTPDePontaAPonta(t *testing.T) {
	recorder := &idempotencyRecorder{}
	server := recordingServer(t, recorder)
	cases := []struct {
		name        string
		path        string
		idempotency string
		wantType    string
	}{
		{name: "conclui com o status e o corpo", path: "/pedidos"},
		{name: "resposta perdida vira efeito incerto", path: "/perdida", wantType: errorTypeUncertain},
		{name: "resposta perdida com idempotência vira transitória", path: "/perdida", idempotency: "Idempotency-Key", wantType: errorTypeTransient},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			value, log, err := runHTTPActivity(t, server, tc.path, tc.idempotency)

			if tc.wantType != "" {
				requireActivityFailure(t, err, tc.wantType)
				return
			}
			requireCreatedResult(t, value, log, err)
		})
	}
	requireHashedEffectKey(t, recorder.joined())
}
