package core

import (
	"context"
	"errors"
	"maps"
	"slices"
	"strconv"
	"sync"
	"testing"
)

var errOwnerDown = errors.New("detalhe interno do dono")

type changeQuery struct {
	accessToken string
	workspaceID string
	after       string
}

// fakeChangeLog guarda o registro em memória; o cursor é a posição no
// registro, em texto.
type fakeChangeLog struct {
	mu       sync.Mutex
	changes  []Change
	pageSize int
	failure  func(accessToken, after string) error
	queries  []changeQuery
}

func (f *fakeChangeLog) ChangesAfter(_ context.Context, accessToken, workspaceID, after string) (ChangePage, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.queries = append(f.queries, changeQuery{accessToken: accessToken, workspaceID: workspaceID, after: after})
	if f.failure != nil {
		if err := f.failure(accessToken, after); err != nil {
			return ChangePage{}, err
		}
	}
	end := len(f.changes)
	if after == "" {
		return ChangePage{Cursor: strconv.Itoa(end)}, nil
	}
	start, err := strconv.Atoi(after)
	if err != nil || start > end {
		return ChangePage{}, ErrChangesCursorExpired
	}
	if f.pageSize > 0 && start+f.pageSize < end {
		end = start + f.pageSize
	}
	return ChangePage{Changes: slices.Clone(f.changes[start:end]), Cursor: strconv.Itoa(end), HasMore: end < len(f.changes)}, nil
}

func (f *fakeChangeLog) record(changes ...Change) {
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

type changeLogs struct {
	board      *fakeChangeLog
	run        *fakeChangeLog
	task       *fakeChangeLog
	assistance *fakeChangeLog
}

func newChangeLogs() changeLogs {
	return changeLogs{board: &fakeChangeLog{}, run: &fakeChangeLog{}, task: &fakeChangeLog{}, assistance: &fakeChangeLog{}}
}

func (l changeLogs) ports() map[ChangeOwner]ChangeLog {
	return map[ChangeOwner]ChangeLog{OwnerBoard: l.board, OwnerRun: l.run, OwnerTask: l.task, OwnerAssistance: l.assistance}
}

func watching(logs changeLogs, resumeFrom map[ChangeOwner]string, watched ...WatchedResource) *Watch {
	return NewWatch(logs.ports(), "ws-1", watched, resumeFrom)
}

func cardChange(boardID, cardID string, revision int64) Change {
	return Change{
		Resource: ChangedResource{Type: "card", ID: cardID, Revision: revision},
		Scope:    ChangeScope{BoardID: boardID, CardID: cardID},
	}
}

func kindsOf(notices []Notice) []NoticeKind {
	kinds := make([]NoticeKind, 0, len(notices))
	for _, notice := range notices {
		kinds = append(kinds, notice.Kind)
	}
	return kinds
}

func mustOpen(t *testing.T, watch *Watch) Round {
	t.Helper()
	round, err := watch.Open(context.Background(), "token-da-ana")
	if err != nil {
		t.Fatalf("abertura falhou: %v", err)
	}
	return round
}

func mustPoll(t *testing.T, watch *Watch) Round {
	t.Helper()
	round, err := watch.Next(context.Background(), "token-da-ana")
	if err != nil {
		t.Fatalf("rodada falhou: %v", err)
	}
	return round
}

func mustPollUntilAsked(t *testing.T, watch *Watch, log *fakeChangeLog) Round {
	t.Helper()
	before := len(log.asked())
	for range 1 << maxConsecutiveFailures {
		if round := mustPoll(t, watch); len(log.asked()) > before {
			return round
		}
	}
	t.Fatal("o dono não voltou a ser consultado")
	return Round{}
}

func mustRest(t *testing.T, watch *Watch, rounds int) {
	t.Helper()
	for range rounds {
		mustPoll(t, watch)
	}
}

func TestChangeOwnerNamedConheceOsTresDonos(t *testing.T) {
	for _, name := range []string{"board", "run", "task"} {
		if owner, known := ChangeOwnerNamed(name); !known || string(owner) != name {
			t.Errorf("o dono %q deveria ser conhecido", name)
		}
	}
	if _, known := ChangeOwnerNamed("process"); known {
		t.Fatal("o process não tem registro de mudanças")
	}
}

func TestWatchedResourceFiltraPeloEscopoDoDonoCerto(t *testing.T) {
	cases := []struct {
		label    string
		resource WatchedResource
		owner    ChangeOwner
		scope    ChangeScope
		want     bool
	}{
		{"quadro do board", WatchedResource{WatchedBoard, "b-1"}, OwnerBoard, ChangeScope{BoardID: "b-1"}, true},
		{"outro quadro", WatchedResource{WatchedBoard, "b-1"}, OwnerBoard, ChangeScope{BoardID: "b-2"}, false},
		{"quadro fora do board", WatchedResource{WatchedBoard, "b-1"}, OwnerRun, ChangeScope{BoardID: "b-1"}, false},
		{"cartão no board", WatchedResource{WatchedCard, "c-1"}, OwnerBoard, ChangeScope{CardID: "c-1"}, true},
		{"cartão no run", WatchedResource{WatchedCard, "c-1"}, OwnerRun, ChangeScope{CardID: "c-1"}, true},
		{"cartão no task", WatchedResource{WatchedCard, "c-1"}, OwnerTask, ChangeScope{CardID: "c-1"}, true},
		{"outro cartão", WatchedResource{WatchedCard, "c-1"}, OwnerTask, ChangeScope{CardID: "c-2"}, false},
		{"execução no run", WatchedResource{WatchedRun, "r-1"}, OwnerRun, ChangeScope{RunID: "r-1"}, true},
		{"execução no task", WatchedResource{WatchedRun, "r-1"}, OwnerTask, ChangeScope{RunID: "r-1"}, true},
		{"execução fora do run e do task", WatchedResource{WatchedRun, "r-1"}, OwnerBoard, ChangeScope{RunID: "r-1"}, false},
		{"minhas tarefas", WatchedResource{Kind: WatchedMyTasks}, OwnerTask, ChangeScope{}, true},
		{"minhas tarefas fora do task", WatchedResource{Kind: WatchedMyTasks}, OwnerBoard, ChangeScope{}, false},
		{"tipo desconhecido", WatchedResource{"lane", "l-1"}, OwnerBoard, ChangeScope{}, false},
	}
	for _, test := range cases {
		t.Run(test.label, func(t *testing.T) {
			if got := test.resource.covers(test.owner, test.scope); got != test.want {
				t.Fatalf("esperado %v, recebido %v", test.want, got)
			}
		})
	}
}

func TestWatchAbreComOFimDosRegistrosEOReady(t *testing.T) {
	logs := newChangeLogs()
	logs.board.record(cardChange("b-1", "c-1", 1), cardChange("b-1", "c-2", 1))
	watch := watching(logs, nil, WatchedResource{WatchedCard, "c-1"})

	round := mustOpen(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeReady}) {
		t.Fatalf("a abertura sem retomada só avisa ready: %+v", round.Notices)
	}
	want := map[ChangeOwner]string{OwnerBoard: "2", OwnerRun: "0", OwnerTask: "0"}
	if !maps.Equal(round.Notices[0].ResumeAt, want) {
		t.Fatalf("ponto de retomada inesperado: %v", round.Notices[0].ResumeAt)
	}
	for _, log := range []*fakeChangeLog{logs.board, logs.run, logs.task} {
		if queries := log.asked(); len(queries) != 1 || queries[0] != (changeQuery{"token-da-ana", "ws-1", ""}) {
			t.Fatalf("cada dono do cartão é consultado do fim uma vez: %+v", queries)
		}
	}
}

func TestWatchConsultaSoOsDonosDosRecursosPedidos(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, map[ChangeOwner]string{OwnerTask: "3"}, WatchedResource{WatchedBoard, "b-1"})

	round := mustOpen(t, watch)

	if len(logs.run.asked()) != 0 || len(logs.task.asked()) != 0 {
		t.Fatal("o quadro só lê o registro do board")
	}
	if _, kept := round.Notices[0].ResumeAt[OwnerTask]; kept {
		t.Fatal("o cursor de um dono que a tela não pediu sai do ponto de retomada")
	}
}

func TestWatchRetomaDoCursorEAvisaDepoisDoReadySemPerderItem(t *testing.T) {
	logs := newChangeLogs()
	logs.board.record(cardChange("b-1", "c-1", 1), cardChange("b-1", "c-1", 2), cardChange("b-1", "c-1", 3))
	watch := watching(logs, map[ChangeOwner]string{OwnerBoard: "1"}, WatchedResource{WatchedBoard, "b-1"})

	round := mustOpen(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeReady, NoticeChange, NoticeChange}) {
		t.Fatalf("avisos inesperados: %+v", kindsOf(round.Notices))
	}
	if logs.board.asked()[0].after != "1" {
		t.Fatalf("a retomada consulta depois do cursor recebido: %+v", logs.board.asked())
	}
	resumes := []string{round.Notices[0].ResumeAt[OwnerBoard], round.Notices[1].ResumeAt[OwnerBoard], round.Notices[2].ResumeAt[OwnerBoard]}
	if !slices.Equal(resumes, []string{"1", "1", "3"}) {
		t.Fatalf("só o último aviso da página leva o cursor do fim dela: %v", resumes)
	}
	if round.Notices[1].Change.Resource.Revision != 2 || round.Notices[1].Owner != OwnerBoard {
		t.Fatalf("primeiro aviso inesperado: %+v", round.Notices[1])
	}
}

func TestWatchJuntaOsDonosDoCartaoNaOrdemFixa(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, WatchedResource{WatchedCard, "c-1"})
	mustOpen(t, watch)
	logs.task.record(Change{Resource: ChangedResource{"task", "t-1", 1}, Scope: ChangeScope{CardID: "c-1", TaskID: "t-1"}})
	logs.run.record(Change{Resource: ChangedResource{"run", "r-1", 4}, Scope: ChangeScope{CardID: "c-1", RunID: "r-1"}})
	logs.board.record(cardChange("b-1", "c-1", 7))

	round := mustPoll(t, watch)

	owners := []ChangeOwner{}
	for _, notice := range round.Notices {
		owners = append(owners, notice.Owner)
	}
	if !slices.Equal(owners, []ChangeOwner{OwnerBoard, OwnerRun, OwnerTask}) {
		t.Fatalf("os avisos saem por dono, na ordem fixa: %v", owners)
	}
	want := map[ChangeOwner]string{OwnerBoard: "1", OwnerRun: "1", OwnerTask: "1"}
	if !maps.Equal(round.Notices[2].ResumeAt, want) {
		t.Fatalf("o último aviso leva todos os cursores: %v", round.Notices[2].ResumeAt)
	}
}

func TestWatchAvancaOPontoDeRetomadaQuandoSoHaItensDeOutrosRecursos(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, WatchedResource{WatchedBoard, "b-1"})
	mustOpen(t, watch)
	logs.board.record(cardChange("b-1", "c-1", 1), cardChange("b-2", "c-9", 1))

	round := mustPoll(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeChange}) {
		t.Fatalf("o último item da página é de outro quadro, e o aviso do b-1 já leva o fim da página: %v", kindsOf(round.Notices))
	}
	if round.Notices[0].ResumeAt[OwnerBoard] != "2" {
		t.Fatalf("o aviso leva o cursor do fim da página: %v", round.Notices[0].ResumeAt)
	}

	logs.board.record(cardChange("b-2", "c-9", 2))
	round = mustPoll(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeProgress}) || round.Notices[0].ResumeAt[OwnerBoard] != "3" {
		t.Fatalf("item só de outro quadro move o ponto de retomada sem evento: %+v", round.Notices)
	}
}

func TestWatchFicaQuietoSemItensNovos(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, watchedBoard("b-1"))
	mustOpen(t, watch)

	round := mustPoll(t, watch)

	if len(round.Notices) != 0 || round.MoreNow {
		t.Fatalf("sem itens novos, nenhum aviso: %+v", round)
	}
}

func watchedBoard(boardID string) WatchedResource {
	return WatchedResource{Kind: WatchedBoard, ID: boardID}
}

func TestWatchPedeOutraRodadaJaQuandoODonoTemMais(t *testing.T) {
	logs := newChangeLogs()
	logs.board.pageSize = 1
	watch := watching(logs, nil, watchedBoard("b-1"))
	mustOpen(t, watch)
	logs.board.record(cardChange("b-1", "c-1", 1), cardChange("b-1", "c-1", 2))

	first := mustPoll(t, watch)
	second := mustPoll(t, watch)

	if !first.MoreNow || second.MoreNow {
		t.Fatalf("hasMore pede a rodada seguinte na hora: %v e %v", first.MoreNow, second.MoreNow)
	}
	if len(first.Notices) != 1 || len(second.Notices) != 1 || second.Notices[0].ResumeAt[OwnerBoard] != "2" {
		t.Fatalf("uma página por rodada: %+v e %+v", first.Notices, second.Notices)
	}
}

// O dono tira da página o que a pessoa não pode ler, e o cursor anda assim
// mesmo.
type filteredChangeLog struct {
	pages []ChangePage
	asked []string
}

func (f *filteredChangeLog) ChangesAfter(_ context.Context, _, _, after string) (ChangePage, error) {
	f.asked = append(f.asked, after)
	page := f.pages[0]
	f.pages = f.pages[1:]
	return page, nil
}

func TestWatchAvancaCaladoPelaPaginaQueODonoFiltrou(t *testing.T) {
	tasks := &filteredChangeLog{pages: []ChangePage{
		{Cursor: "1"},
		{Cursor: "101", HasMore: true},
		{Cursor: "101"},
	}}
	watch := NewWatch(map[ChangeOwner]ChangeLog{OwnerTask: tasks}, "ws-1", []WatchedResource{{Kind: WatchedMyTasks}}, nil)
	mustOpen(t, watch)

	filtered := mustPoll(t, watch)
	mustPoll(t, watch)

	if len(filtered.Notices) != 0 || !filtered.MoreNow {
		t.Fatalf("página filtrada não avisa nada e pede a seguinte: %+v", filtered)
	}
	if want := []string{"", "1", "101"}; !slices.Equal(tasks.asked, want) {
		t.Fatalf("o cursor anda pela página filtrada: %v, esperado %v", tasks.asked, want)
	}
}

func TestWatchTiraDaConexaoODonoQueRecusaALeitura(t *testing.T) {
	logs := newChangeLogs()
	logs.board.failWith(func(string, string) error { return ErrChangesForbidden })
	watch := watching(logs, nil, WatchedResource{WatchedCard, "c-1"})

	round := mustOpen(t, watch)
	mustPoll(t, watch)

	if !slices.Equal(round.Forbidden, []ChangeOwner{OwnerBoard}) {
		t.Fatalf("o board sai da conexão: %v", round.Forbidden)
	}
	if len(logs.board.asked()) != 1 || len(logs.run.asked()) != 2 || len(logs.task.asked()) != 2 {
		t.Fatalf("o board não é mais consultado, os outros sim: %d %d %d",
			len(logs.board.asked()), len(logs.run.asked()), len(logs.task.asked()))
	}
}

func TestWatchRecomecaDoFimEAvisaResetQuandoOCursorVence(t *testing.T) {
	logs := newChangeLogs()
	logs.board.record(cardChange("b-1", "c-1", 1), cardChange("b-1", "c-1", 2))
	logs.board.failWith(func(_, after string) error {
		if after == "1" {
			return ErrChangesCursorExpired
		}
		return nil
	})
	watch := watching(logs, map[ChangeOwner]string{OwnerBoard: "1"}, watchedBoard("b-1"))

	round := mustOpen(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeReady, NoticeReset}) {
		t.Fatalf("o cursor vencido vira reset depois do ready: %v", kindsOf(round.Notices))
	}
	if round.Notices[1].ResumeAt[OwnerBoard] != "2" || round.Notices[1].Owner != OwnerBoard {
		t.Fatalf("o reset leva o fim do registro: %+v", round.Notices[1])
	}
	afters := []string{logs.board.asked()[0].after, logs.board.asked()[1].after}
	if !slices.Equal(afters, []string{"1", ""}) {
		t.Fatalf("depois do 410, o dono é consultado sem cursor: %v", afters)
	}
}

func TestWatchContaComoFalhaOResetQueNaoConsegueRecomecar(t *testing.T) {
	logs := newChangeLogs()
	logs.board.failWith(func(_, after string) error {
		if after == "" {
			return errOwnerDown
		}
		return ErrChangesCursorExpired
	})
	watch := watching(logs, map[ChangeOwner]string{OwnerBoard: "1"}, watchedBoard("b-1"))

	round := mustOpen(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeReady}) || round.Notices[0].ResumeAt[OwnerBoard] != "1" {
		t.Fatalf("sem o fim do registro, o cursor fica e não há reset: %+v", round.Notices)
	}
}

func TestWatchNaoMudaNadaQuandoUmDonoRecusaOToken(t *testing.T) {
	logs := newChangeLogs()
	logs.board.record(cardChange("b-1", "c-1", 1))
	logs.run.failWith(func(accessToken, _ string) error {
		if accessToken == "token-vencido" {
			return ErrUnauthenticated
		}
		return nil
	})
	watch := watching(logs, map[ChangeOwner]string{OwnerBoard: "0"}, WatchedResource{WatchedCard, "c-1"})

	_, err := watch.Open(context.Background(), "token-vencido")
	if !errors.Is(err, ErrUnauthenticated) {
		t.Fatalf("o 401 de um dono recusa a rodada: %v", err)
	}
	round := mustOpen(t, watch)

	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeReady, NoticeChange}) {
		t.Fatalf("a rodada repetida com o token renovado entrega o item: %v", kindsOf(round.Notices))
	}
}

func TestWatchEncerraDepoisDeFalhasSeguidasDoMesmoDono(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, watchedBoard("b-1"))
	mustOpen(t, watch)
	logs.board.failWith(func(string, string) error { return errOwnerDown })

	for range maxConsecutiveFailures - 1 {
		mustPollUntilAsked(t, watch, logs.board)
	}
	mustRest(t, watch, 1<<(maxConsecutiveFailures-2))
	_, err := watch.Next(context.Background(), "token-da-ana")

	if !errors.Is(err, ErrChangesUnavailable) || !errors.Is(err, errOwnerDown) {
		t.Fatalf("a quinta falha seguida encerra: %v", err)
	}
}

func TestWatchDobraODescansoDoDonoQueFalhaSemAtrasarOsOutros(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, WatchedResource{WatchedCard, "c-1"})
	mustOpen(t, watch)
	logs.board.failWith(func(string, string) error { return errOwnerDown })
	boardBefore, runBefore := len(logs.board.asked()), len(logs.run.asked())

	var askedAt []int
	for round := range 11 {
		seen := len(logs.board.asked())
		mustPoll(t, watch)
		if len(logs.board.asked()) > seen {
			askedAt = append(askedAt, round)
		}
	}

	if !slices.Equal(askedAt, []int{0, 2, 5, 10}) {
		t.Fatalf("o descanso dobra a cada falha: consultado nas rodadas %v, %d consultas", askedAt, len(logs.board.asked())-boardBefore)
	}
	if asked := len(logs.run.asked()) - runBefore; asked != 11 {
		t.Fatalf("os outros donos seguem em todas as rodadas: %d", asked)
	}
}

func TestWatchNaoGastaODescansoQuandoARodadaRecusaOToken(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, WatchedResource{WatchedCard, "c-1"})
	mustOpen(t, watch)
	logs.board.failWith(func(string, string) error { return errOwnerDown })
	mustPoll(t, watch)
	asked := len(logs.board.asked())
	logs.run.failWith(func(string, string) error { return ErrUnauthenticated })

	_, err := watch.Next(context.Background(), "token-da-ana")
	logs.run.failWith(nil)
	mustPoll(t, watch)

	if !errors.Is(err, ErrUnauthenticated) || len(logs.board.asked()) != asked {
		t.Fatalf("a rodada recusada não conta como descanso: %v, %d consultas", err, len(logs.board.asked())-asked)
	}
}

func TestWatchZeraAsFalhasDoDonoQueVoltaAResponder(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, watchedBoard("b-1"))
	logs.board.failWith(func(string, string) error { return errOwnerDown })
	if _, err := watch.Open(context.Background(), "token-da-ana"); err != nil {
		t.Fatalf("a falha na abertura não recusa a conexão: %v", err)
	}
	for range maxConsecutiveFailures - 2 {
		mustPollUntilAsked(t, watch, logs.board)
	}
	logs.board.failWith(nil)
	recovered := mustPollUntilAsked(t, watch, logs.board)
	logs.board.failWith(func(string, string) error { return errOwnerDown })

	for range maxConsecutiveFailures - 1 {
		mustPollUntilAsked(t, watch, logs.board)
	}

	if len(recovered.Notices) != 0 || recovered.MoreNow {
		t.Fatalf("o dono que volta começa do fim, sem aviso: %+v", recovered)
	}
}

func TestWatchDevolveOErroDoContextoSemMudarNada(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, nil, watchedBoard("b-1"))
	mustOpen(t, watch)
	logs.board.record(cardChange("b-1", "c-1", 1))
	ctx, cancel := context.WithCancel(context.Background())
	cancel()

	_, err := watch.Next(ctx, "token-da-ana")
	round := mustPoll(t, watch)

	if !errors.Is(err, context.Canceled) {
		t.Fatalf("o contexto cancelado encerra a rodada: %v", err)
	}
	if !slices.Equal(kindsOf(round.Notices), []NoticeKind{NoticeChange}) {
		t.Fatalf("a rodada cancelada não consumiu o item: %v", kindsOf(round.Notices))
	}
}

func TestWatchSugestoesConsultaSoOAssistanceEAvisaCadaMudanca(t *testing.T) {
	logs := newChangeLogs()
	watch := watching(logs, map[ChangeOwner]string{OwnerAssistance: "0"}, WatchedResource{Kind: WatchedSuggestions})
	logs.assistance.record(Change{Resource: ChangedResource{Type: "suggestion", ID: "s-1", Revision: 3}})

	round, err := watch.Open(context.Background(), "token-da-ana")

	if err != nil {
		t.Fatalf("erro inesperado: %v", err)
	}
	var announced []ChangedResource
	for _, notice := range round.Notices {
		if notice.Kind == NoticeChange {
			announced = append(announced, notice.Change.Resource)
		}
	}
	want := ChangedResource{Type: "suggestion", ID: "s-1", Revision: 3}
	if len(announced) != 1 || announced[0] != want {
		t.Fatalf("esperava o aviso da sugestão, recebido %+v", announced)
	}
	if len(logs.board.asked())+len(logs.run.asked())+len(logs.task.asked()) != 0 {
		t.Fatal("só o assistance deveria ser consultado")
	}
}
