package core

import (
	"context"
	"errors"
	"slices"
)

// ChangeOwner é o serviço dono de um registro de mudanças: cada um registra só
// o que é dele (ADR 0045).
type ChangeOwner string

const (
	OwnerBoard ChangeOwner = "board"
	OwnerRun   ChangeOwner = "run"
	OwnerTask  ChangeOwner = "task"

	OwnerAssistance ChangeOwner = "assistance"
)

// NOTE: a ordem fixa dá a mesma sequência de avisos a cada rodada.
var changeOwners = []ChangeOwner{OwnerBoard, OwnerRun, OwnerTask, OwnerAssistance}

// ChangeOwnerNamed devolve o dono pelo nome; false quando o nome não é de um
// dono conhecido.
func ChangeOwnerNamed(name string) (ChangeOwner, bool) {
	owner := ChangeOwner(name)
	return owner, slices.Contains(changeOwners, owner)
}

var (
	ErrChangesForbidden     = errors.New("o dono recusou a leitura do registro de mudanças")
	ErrChangesCursorExpired = errors.New("o cursor do registro de mudanças venceu")
	ErrChangesUnavailable   = errors.New("o registro de mudanças falhou seguidas vezes")
)

// Change diz que um recurso mudou para uma revisão, com o escopo em que ele
// vive (quadro, cartão, execução, tarefa).
type Change struct {
	Resource ChangedResource
	Scope    ChangeScope
}

type ChangedResource struct {
	Type     string
	ID       string
	Revision int64
}

type ChangeScope struct {
	BoardID string
	CardID  string
	RunID   string
	TaskID  string
}

// ChangePage traz as mudanças depois do cursor pedido, o cursor depois delas e
// se o registro tem mais para ler agora.
type ChangePage struct {
	Changes []Change
	Cursor  string
	HasMore bool
}

// ChangeLog é a porta do registro de mudanças de um dono, lido com o Bearer de
// quem está logado; o dono entrega só o que a pessoa pode ler (rule
// services-bff).
//
// NOTE: after vazio pede só o cursor do fim do registro agora. O 401 do dono
// vira ErrUnauthenticated, o 403 ErrChangesForbidden e o 410 de cursor vencido
// ErrChangesCursorExpired.
type ChangeLog interface {
	ChangesAfter(ctx context.Context, accessToken, workspaceID, after string) (ChangePage, error)
}

type WatchedKind string

const (
	WatchedBoard   WatchedKind = "board"
	WatchedCard    WatchedKind = "card"
	WatchedRun     WatchedKind = "run"
	WatchedMyTasks WatchedKind = "tasks"

	WatchedSuggestions WatchedKind = "suggestions"
)

// WatchedResource é um recurso que a tela acompanha; "minhas tarefas" e as
// sugestões não têm ID.
type WatchedResource struct {
	Kind WatchedKind
	ID   string
}

// NOTE: o cartão junta o que o board, o run e o task registram sobre ele; a
// execução, o que o run e o task registram; "minhas tarefas" é o registro do
// task inteiro, e as sugestões, o do assistance, que os donos já recortam para
// a pessoa.
func (w WatchedResource) owners() []ChangeOwner {
	switch w.Kind {
	case WatchedBoard:
		return []ChangeOwner{OwnerBoard}
	case WatchedCard:
		return []ChangeOwner{OwnerBoard, OwnerRun, OwnerTask}
	case WatchedRun:
		return []ChangeOwner{OwnerRun, OwnerTask}
	case WatchedMyTasks:
		return []ChangeOwner{OwnerTask}
	case WatchedSuggestions:
		return []ChangeOwner{OwnerAssistance}
	}
	return nil
}

// WHY: filtrar pelo recurso da tela é recorte, e não autorização: o dono já
// devolveu só o que a pessoa pode ler (rule services-bff).
func (w WatchedResource) covers(owner ChangeOwner, scope ChangeScope) bool {
	if !slices.Contains(w.owners(), owner) {
		return false
	}
	switch w.Kind {
	case WatchedBoard:
		return scope.BoardID == w.ID
	case WatchedCard:
		return scope.CardID == w.ID
	case WatchedRun:
		return scope.RunID == w.ID
	case WatchedMyTasks, WatchedSuggestions:
		return true
	}
	return false
}
