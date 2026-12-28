package main

import (
	"maps"
	"net/http"
	"strings"
	"testing"
	"testing/synctest"
	"time"

	"apps/backend/backoffice-bff/internal/core"
)

func TestRealtimeStreamAbreComRetryEReadyComOCursorDosDonos(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		owners.board.record(cardOfBoard("b-1", "c-1", 1), cardOfBoard("b-1", "c-2", 1))

		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		defer stream.disconnect()

		frames := stream.recorder.frames()
		if len(frames) != 2 || frames[0].retry != "3000" || frames[1].event != "ready" || frames[1].data != "{}" {
			t.Fatalf("a abertura é o retry e o ready: %+v", frames)
		}
		if resume := decodeResumePoint(frames[1].id); !maps.Equal(resume, map[core.ChangeOwner]string{core.OwnerBoard: "2"}) {
			t.Fatalf("o id do ready é o cursor do fim do board: %v", resume)
		}
		if queries := owners.board.asked(); len(queries) != 1 || queries[0] != (changeQuery{"token-da-ana", "ws-1", ""}) {
			t.Fatalf("a abertura consulta o board do fim, com o token da sessão: %+v", queries)
		}
		if len(owners.run.asked()) != 0 || len(owners.task.asked()) != 0 {
			t.Fatal("o quadro só lê o registro do board")
		}
	})
}

func TestRealtimeStreamRespondeComOsCabecalhosDoFluxo(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		stream := openStream(realtimeRouter(&stubProvider{}, newRealtimeOwners()), streamRequest(boardStream))
		defer stream.disconnect()

		header := stream.recorder.header
		if stream.recorder.status != http.StatusOK || header.Get("Content-Type") != "text/event-stream" {
			t.Fatalf("status ou tipo inesperado: %d %q", stream.recorder.status, header.Get("Content-Type"))
		}
		if header.Get("Cache-Control") != "no-cache, no-transform" || header.Get("X-Accel-Buffering") != "no" {
			t.Fatalf("o fluxo não pode ser guardado nem comprimido: %v", header)
		}
		if header.Get(requestIDHeader) == "" {
			t.Fatal("o fluxo também devolve o X-Request-Id")
		}
	})
}

func TestRealtimeStreamEntregaACadaCicloSoAsMudancasDosRecursosPedidos(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		defer stream.disconnect()
		owners.board.record(cardOfBoard("b-2", "c-9", 1), cardOfBoard("b-1", "c-1", 2))

		waitFor(pollInterval - time.Millisecond)
		before := len(stream.events("change"))
		waitFor(time.Millisecond)
		changes := stream.events("change")

		if before != 0 || len(changes) != 1 {
			t.Fatalf("o aviso sai no ciclo de 2 s e só do b-1: %d antes, %+v depois", before, changes)
		}
		want := changeEvent{
			Resource: changedResource{Type: "card", ID: "c-1", Revision: 2},
			Scope:    changeScope{BoardID: "b-1", CardID: "c-1"},
		}
		if got := changeOf(t, changes[0]); got != want {
			t.Fatalf("data inesperado: %+v", got)
		}
		if resume := decodeResumePoint(changes[0].id); resume[core.OwnerBoard] != "2" {
			t.Fatalf("o id do evento é o cursor depois da página: %v", resume)
		}
	})
}

func TestRealtimeStreamMoveOLastEventIDSemEventoQuandoSoMudaOutroRecurso(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		defer stream.disconnect()
		owners.board.record(cardOfBoard("b-2", "c-9", 1))

		waitFor(pollInterval)

		frames := stream.recorder.frames()
		last := frames[len(frames)-1]
		if len(stream.events("change")) != 0 || last.event != "" || last.data != "" {
			t.Fatalf("mudança de outro quadro não vira evento: %+v", frames)
		}
		if resume := decodeResumePoint(last.id); resume[core.OwnerBoard] != "1" {
			t.Fatalf("o bloco só com id leva o cursor novo: %v", resume)
		}
	})
}

func TestRealtimeStreamRetomaPeloLastEventIDSemPerderNemRepetir(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		router := realtimeRouter(&stubProvider{}, owners)
		first := openStream(router, streamRequest(boardStream))
		owners.board.record(cardOfBoard("b-1", "c-1", 1), cardOfBoard("b-1", "c-1", 2))
		waitFor(pollInterval)
		delivered := first.events("change")
		first.disconnect()
		owners.board.record(cardOfBoard("b-1", "c-1", 3))
		lastEventID := delivered[len(delivered)-1].id

		second := openStream(router, resumingFrom(streamRequest(boardStream), lastEventID))
		defer second.disconnect()

		resumed := second.events("change")
		if len(delivered) != 2 || len(resumed) != 1 || changeOf(t, resumed[0]).Resource.Revision != 3 {
			t.Fatalf("a retomada entrega só o que veio depois: %+v e %+v", delivered, resumed)
		}
		if ready := second.events("ready"); len(ready) != 1 || ready[0].id != lastEventID {
			t.Fatalf("o ready da retomada parte do Last-Event-ID: %+v", ready)
		}
		queries := owners.board.asked()
		if opening := queries[len(queries)-1]; opening.after != "2" {
			t.Fatalf("a abertura retomada consulta depois do cursor do Last-Event-ID: %+v", opening)
		}
	})
}

func TestRealtimeStreamComecaDoFimComLastEventIDInvalido(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()

		stream := openStream(realtimeRouter(&stubProvider{}, owners), resumingFrom(streamRequest(boardStream), "não é cursor"))
		defer stream.disconnect()

		if queries := owners.board.asked(); len(queries) != 1 || queries[0].after != "" {
			t.Fatalf("o Last-Event-ID inválido vale como ausente: %+v", queries)
		}
		if len(stream.events("ready")) != 1 {
			t.Fatal("o canal abre normalmente")
		}
	})
}

func TestRealtimeStreamMandaComentarioDeManutencaoACada15Segundos(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		stream := openStream(realtimeRouter(&stubProvider{}, newRealtimeOwners()), streamRequest(boardStream))
		defer stream.disconnect()

		waitFor(keepaliveInterval - time.Millisecond)
		before := stream.comments()
		waitFor(time.Millisecond)
		first := stream.comments()
		waitFor(keepaliveInterval)

		if before != 0 || first != 1 || stream.comments() != 2 {
			t.Fatalf("um comentário a cada 15 s: %d, %d, %d", before, first, stream.comments())
		}
		if frames := stream.recorder.frames(); frames[len(frames)-1].comment != "keepalive" {
			t.Fatalf("comentário inesperado: %+v", frames[len(frames)-1])
		}
		if !stream.recorder.writeDeadline().Equal(time.Now().Add(streamWriteTimeout)) {
			t.Fatalf("o prazo de escrita é renovado a cada escrita: %v", stream.recorder.writeDeadline())
		}
	})
}

func TestRealtimeStreamEncerraNoPrazoMaximo(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		stream := openStream(realtimeRouter(&stubProvider{}, newRealtimeOwners()), streamRequest(boardStream))

		waitFor(realtimeMaxAge - time.Millisecond)
		openBefore := !stream.ended()
		waitFor(time.Millisecond)

		if !openBefore || !stream.ended() {
			t.Fatalf("o fluxo dura 10 minutos: aberto antes %v, encerrado depois %v", openBefore, stream.ended())
		}
		if reason := endReason(t, output); reason != string(endMaxAge) {
			t.Fatalf("motivo inesperado no log: %q", reason)
		}
		if !stream.recorder.writeDeadline().Equal(time.Now().Add(streamWriteTimeout)) {
			t.Fatal("o fim da resposta sai com prazo de escrita novo")
		}
	})
}

func TestRealtimeStreamEncerraQuandoOClienteDesconecta(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))

		stream.cancel()
		synctest.Wait()
		queriesAtEnd := len(owners.board.asked())
		waitFor(2 * pollInterval)

		if !stream.ended() || len(owners.board.asked()) != queriesAtEnd {
			t.Fatal("o cliente que saiu encerra o fluxo e as consultas")
		}
		if reason := endReason(t, output); reason != string(endClientGone) {
			t.Fatalf("motivo inesperado no log: %q", reason)
		}
	})
}

func TestRealtimeStreamEncerraQuandoAEscritaFalha(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		stream := openStream(realtimeRouter(&stubProvider{}, newRealtimeOwners()), streamRequest(boardStream))
		stream.recorder.breakPipe()

		waitFor(keepaliveInterval)

		if !stream.ended() || endReason(t, output) != string(endClientGone) {
			t.Fatal("a escrita recusada encerra o fluxo")
		}
	})
}

func TestRealtimeStreamEncerraQuandoAEscritaDosAvisosFalha(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		stream.recorder.breakPipe()
		owners.board.record(cardOfBoard("b-1", "c-1", 1))

		waitFor(pollInterval)

		if !stream.ended() || endReason(t, output) != string(endClientGone) {
			t.Fatal("o aviso que não chega ao cliente encerra o fluxo")
		}
	})
}

func TestRealtimeStreamRenovaASessaoNaAberturaEGravaOsCookies(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		owners.board.failWith(func(accessToken, _ string) error {
			if accessToken == "token-da-ana" {
				return core.ErrUnauthenticated
			}
			return nil
		})
		provider := &stubProvider{refreshed: core.Tokens{AccessToken: "token-novo", IDToken: "id-novo", ExpiresIn: time.Hour}}

		stream := openStream(realtimeRouter(provider, owners), streamRequest(boardStream))
		defer stream.disconnect()
		waitFor(pollInterval)

		response := &http.Response{Header: stream.recorder.header}
		if cookie := cookieNamed(response, accessCookie); cookie == nil || cookie.Value != "token-novo" {
			t.Fatalf("os cookies renovados vão na resposta antes do primeiro byte: %v", response.Cookies())
		}
		if stream.recorder.status != http.StatusOK || len(stream.events("ready")) != 1 {
			t.Fatal("o canal abre com a sessão renovada")
		}
		queries := owners.board.asked()
		if len(queries) != 3 || queries[1].accessToken != "token-novo" || queries[2].accessToken != "token-novo" {
			t.Fatalf("depois da renovação, o canal usa o token novo: %+v", queries)
		}
	})
}

func TestRealtimeStreamEncerraQuandoUmDonoRecusaOTokenNoMeio(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		owners.board.failWith(failingAlways(core.ErrUnauthenticated))

		waitFor(pollInterval)

		if !stream.ended() || endReason(t, output) != string(endSessionExpired) {
			t.Fatal("o 401 de um dono no meio do fluxo encerra a resposta")
		}
	})
}

func TestRealtimeStreamTiraODonoQueResponde403(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		owners := newRealtimeOwners()
		owners.board.failWith(failingAlways(core.ErrChangesForbidden))

		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest("workspaceId=ws-1&resource=card:c-1"))
		defer stream.disconnect()
		waitFor(2 * pollInterval)

		if stream.ended() || len(stream.events("ready")) != 1 {
			t.Fatal("o 403 de um dono não encerra o canal nem vira erro")
		}
		if len(owners.board.asked()) != 1 || len(owners.run.asked()) != 3 || len(owners.task.asked()) != 3 {
			t.Fatalf("o board sai da conexão, o run e o task seguem: %d %d %d",
				len(owners.board.asked()), len(owners.run.asked()), len(owners.task.asked()))
		}
		if owner := loggedOwner(t, output, "realtime_owner_forbidden"); owner != "board" {
			t.Fatalf("a saída do dono fica no log: %q", owner)
		}
	})
}

func TestRealtimeStreamTransformaO410EmReset(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		owners := newRealtimeOwners()
		owners.board.record(cardOfBoard("b-1", "c-1", 1), cardOfBoard("b-1", "c-1", 2), cardOfBoard("b-1", "c-1", 3))
		owners.board.failWith(func(_, after string) error {
			if after == "1" {
				return core.ErrChangesCursorExpired
			}
			return nil
		})
		lastEventID := encodeResumePoint(map[core.ChangeOwner]string{core.OwnerBoard: "1"})

		stream := openStream(realtimeRouter(&stubProvider{}, owners), resumingFrom(streamRequest(boardStream), lastEventID))
		defer stream.disconnect()

		resets := stream.events("reset")
		if len(resets) != 1 || resets[0].data != "{}" {
			t.Fatalf("o cursor vencido vira um evento reset: %+v", stream.recorder.frames())
		}
		if resume := decodeResumePoint(resets[0].id); resume[core.OwnerBoard] != "3" {
			t.Fatalf("o reset leva o cursor do fim do registro: %v", resume)
		}
		if owner := loggedOwner(t, output, "realtime_cursor_expired"); owner != "board" {
			t.Fatalf("o cursor vencido fica no log: %q", owner)
		}
	})
}

func TestRealtimeStreamConsultaDeNovoNaHoraQuandoODonoTemMais(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		owners.board.pageSize = 1
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		defer stream.disconnect()
		owners.board.record(cardOfBoard("b-1", "c-1", 1), cardOfBoard("b-1", "c-1", 2), cardOfBoard("b-1", "c-1", 3))

		waitFor(pollInterval)

		if changes := stream.events("change"); len(changes) != 3 {
			t.Fatalf("as três páginas chegam no mesmo instante: %+v", changes)
		}
		if queries := owners.board.asked(); len(queries) != 4 {
			t.Fatalf("a abertura e três consultas seguidas: %+v", queries)
		}
	})
}

// NOTE: as consultas caem nas rodadas 1, 3, 6, 11 e 20: o descanso do dono que
// falha dobra a cada vez (internal/core/watch.go).
const fifthFailureRound = 20

func TestRealtimeStreamEncerraDepoisDeFalhasSeguidasDoDono(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		output := captureLogs(t, "info")
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest(boardStream))
		owners.board.failWith(failingAlways(errOwnerDown))

		waitFor(fifthFailureRound*pollInterval - pollInterval)
		openAfterFour := !stream.ended()
		waitFor(pollInterval)

		if !openAfterFour || !stream.ended() {
			t.Fatalf("a quinta falha seguida encerra: aberto depois de quatro %v", openAfterFour)
		}
		if reason := endReason(t, output); reason != string(endOwnerUnavailable) {
			t.Fatalf("motivo inesperado no log: %q", reason)
		}
		if count := strings.Count(output.String(), "realtime_owner_unavailable"); count != 1 {
			t.Fatalf("a falha do dono fica no log uma vez, no encerramento: %d linhas", count)
		}
	})
}

func TestRealtimeStreamJuntaAExecucaoEMinhasTarefas(t *testing.T) {
	synctest.Test(t, func(t *testing.T) {
		owners := newRealtimeOwners()
		stream := openStream(realtimeRouter(&stubProvider{}, owners), streamRequest("workspaceId=ws-1&resource=run:r-1&resource=tasks:mine"))
		defer stream.disconnect()
		owners.run.record(core.Change{Resource: core.ChangedResource{Type: "run", ID: "r-1", Revision: 4}, Scope: core.ChangeScope{RunID: "r-1"}})
		owners.task.record(core.Change{Resource: core.ChangedResource{Type: "task", ID: "t-9", Revision: 1}, Scope: core.ChangeScope{TaskID: "t-9"}})

		waitFor(pollInterval)

		changes := stream.events("change")
		if len(changes) != 2 || changeOf(t, changes[0]).Resource.Type != "run" || changeOf(t, changes[1]).Resource.ID != "t-9" {
			t.Fatalf("a execução vem do run e minhas tarefas, do task inteiro: %+v", changes)
		}
		if len(owners.board.asked()) != 0 {
			t.Fatal("o board não é consultado para a execução nem para as tarefas")
		}
	})
}
