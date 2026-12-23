package dynamo

import (
	"context"
	"errors"
	"strings"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

var (
	checkKey  = core.CacheKey{WorkspaceID: "w1", ConnectionID: "c1", Destination: "https://api.example.com", Path: "/cpf/{valor}", Value: "11122233344"}
	digestKey = []byte("chave de teste")
)

func TestChecksGravaSoOResumoDoValor(t *testing.T) {
	client := &fakeClient{}
	until := time.Unix(2000, 0)

	err := NewChecks(client, "t", digestKey).Write(context.Background(), checkKey, core.VerdictRefused, until)

	if err != nil || len(client.puts) != 1 {
		t.Fatalf("err = %v", err)
	}
	for name, attribute := range client.puts[0].Item {
		if text, ok := attribute.(*types.AttributeValueMemberS); ok && strings.Contains(text.Value, checkKey.Value) {
			t.Errorf("o valor foi gravado em %s", name)
		}
	}
	if got := numberOf(client.puts[0].Item, attrExpiresAt); got != "2000" {
		t.Errorf("prazo = %s", got)
	}
}

func TestChecksLeSoOResultadoNoPrazo(t *testing.T) {
	client := &fakeClient{item: map[string]types.AttributeValue{
		attrVerdict:   stringValue("accepted"),
		attrExpiresAt: epochValue(time.Unix(2000, 0)),
	}}
	checks := NewChecks(client, "t", digestKey)

	verdict, found, err := checks.Read(context.Background(), checkKey, time.Unix(1999, 0))
	if err != nil || !found || verdict != core.VerdictAccepted {
		t.Fatalf("no prazo = %q, %v, %v", verdict, found, err)
	}
	if _, found, err := checks.Read(context.Background(), checkKey, time.Unix(2000, 0)); found || err != nil {
		t.Errorf("vencido: %v, %v", found, err)
	}
}

func TestChecksSemItemNaoAcha(t *testing.T) {
	if _, found, err := NewChecks(&fakeClient{}, "t", digestKey).Read(context.Background(), checkKey, time.Unix(1, 0)); found || err != nil {
		t.Fatalf("%v, %v", found, err)
	}
}

func TestChecksFalhaDaTabela(t *testing.T) {
	broken := errors.New("tabela fora")
	checks := NewChecks(&fakeClient{getErr: broken, putErrs: []error{broken}}, "t", digestKey)

	if _, _, err := checks.Read(context.Background(), checkKey, time.Unix(1, 0)); !errors.Is(err, broken) {
		t.Errorf("leitura: %v", err)
	}
	if err := checks.Write(context.Background(), checkKey, core.VerdictAccepted, time.Unix(1, 0)); !errors.Is(err, broken) {
		t.Errorf("escrita: %v", err)
	}
}

func TestChecksPrazoIlegivel(t *testing.T) {
	client := &fakeClient{item: map[string]types.AttributeValue{
		attrVerdict:   stringValue("accepted"),
		attrExpiresAt: &types.AttributeValueMemberN{Value: "x"},
	}}

	if _, _, err := NewChecks(client, "t", digestKey).Read(context.Background(), checkKey, time.Unix(1, 0)); err == nil {
		t.Fatal("prazo ilegível passou")
	}
}

func TestChecksContaPorPessoa(t *testing.T) {
	client := &fakeClient{}

	taken, err := NewChecks(client, "t", digestKey).TakePerson(context.Background(), core.PersonClaim{PersonID: "p1", Window: time.Unix(60, 0), Limit: 20})

	if err != nil || !taken || len(client.updates) != 1 {
		t.Fatalf("%v, %v", taken, err)
	}
	partition := client.updates[0].Key[attrPK].(*types.AttributeValueMemberS).Value
	if partition != "RATE#PERSON#p1" {
		t.Errorf("PK = %s", partition)
	}
}

func sortKeyFor(t *testing.T, key []byte, cacheKey core.CacheKey) string {
	t.Helper()
	client := &fakeClient{}
	if err := NewChecks(client, "t", key).Write(context.Background(), cacheKey, core.VerdictAccepted, time.Unix(1, 0)); err != nil {
		t.Fatalf("Write: %v", err)
	}
	return client.puts[0].Item[attrSK].(*types.AttributeValueMemberS).Value
}

func TestChecksSeparaPorDestinoEPelaChave(t *testing.T) {
	first := sortKeyFor(t, digestKey, checkKey)
	moved := checkKey
	moved.Destination = "https://nova.example.com"

	if sortKeyFor(t, digestKey, checkKey) != first {
		t.Error("o mesmo pedido mudou de item")
	}
	if sortKeyFor(t, digestKey, moved) == first {
		t.Error("o destino novo reaproveitou o item do antigo")
	}
	if sortKeyFor(t, []byte("outra chave"), checkKey) == first {
		t.Error("o resumo não depende da chave")
	}
}
