package dynamo

import (
	"context"
	"errors"
	"strconv"
	"testing"
	"time"

	"apps/backend/activity-worker/internal/core"
)

func testClaim(capacity int) core.SlotClaim {
	return core.SlotClaim{
		Key:      core.SlotKey{WorkspaceID: "ws", ConnectionID: "c1"},
		Capacity: capacity,
		Holder:   "ws/run/act/1#h1",
		Now:      testAt,
		Until:    testAt.Add(20 * time.Second),
	}
}

func TestSlotsAcquireOcupaAPrimeiraVagaLivre(t *testing.T) {
	claim := testClaim(3)
	start := firstSlot(claim.Holder, claim.Capacity)
	client := &fakeClient{putErrs: []error{conditionalFailure(), nil}}

	lease, acquired, err := NewSlots(client, testTable).Acquire(context.Background(), claim)

	if err != nil || !acquired {
		t.Fatalf("Acquire = %+v, %v, %v", lease, acquired, err)
	}
	wantIndex := (start + 1) % 3
	if lease.Index != wantIndex || lease.Holder != claim.Holder || lease.Key != claim.Key {
		t.Fatalf("vaga %+v, esperava índice %d", lease, wantIndex)
	}
	input := client.puts[1]
	item := input.Item
	if stringAttr(item, attrPK) != "CONN#ws#c1" || stringAttr(item, attrSK) != "SLOT#"+strconv.Itoa(wantIndex) {
		t.Fatalf("item %+v", item)
	}
	if numberOf(item, attrLeaseUntil) != strconv.FormatInt(claim.Until.Unix(), 10) || stringAttr(item, attrHolder) != claim.Holder {
		t.Fatalf("prazo ou dono %+v", item)
	}
	if *input.ConditionExpression != "attribute_not_exists(PK) OR #leaseUntil < :now OR #holder = :holder" {
		t.Fatalf("condição %q", *input.ConditionExpression)
	}
	if numberOf(input.ExpressionAttributeValues, ":now") != strconv.FormatInt(testAt.Unix(), 10) {
		t.Fatalf("agora %+v", input.ExpressionAttributeValues)
	}
}

func TestSlotsAcquireSemVagaLivre(t *testing.T) {
	client := &fakeClient{putErrs: []error{conditionalFailure(), conditionalFailure()}}

	_, acquired, err := NewSlots(client, testTable).Acquire(context.Background(), testClaim(2))

	if err != nil || acquired || len(client.puts) != 2 {
		t.Fatalf("Acquire = %v, %v, tentativas %d", acquired, err, len(client.puts))
	}
}

func TestSlotsAcquireParaNaFalhaDaTabela(t *testing.T) {
	down := errors.New("tabela indisponível")
	client := &fakeClient{putErrs: []error{down}}

	_, _, err := NewSlots(client, testTable).Acquire(context.Background(), testClaim(5))

	if !errors.Is(err, down) || len(client.puts) != 1 {
		t.Fatalf("Acquire = %v, tentativas %d", err, len(client.puts))
	}
}

func TestSlotsRenewELiberamSoComODono(t *testing.T) {
	down := errors.New("tabela indisponível")
	lease := core.Lease{Key: core.SlotKey{WorkspaceID: "ws", ConnectionID: "c1"}, Index: 1, Holder: "ws/run/act/1#h1"}
	cases := []struct {
		name string
		err  error
		want error
	}{
		{name: "do dono"},
		{name: "vaga tomada por outro", err: conditionalFailure(), want: ErrLeaseLost},
		{name: "falha da tabela", err: down, want: down},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			client := &fakeClient{updateErr: tc.err, deleteErr: tc.err}
			slots := NewSlots(client, testTable)
			until := testAt.Add(time.Minute)

			renewErr := slots.Renew(context.Background(), lease, until)
			releaseErr := slots.Release(context.Background(), lease)

			requireLeaseError(t, renewErr, tc.want)
			requireLeaseError(t, releaseErr, tc.want)
			requireHolderCondition(t, client)
			requireRenewedUntil(t, client, until)
		})
	}
}

func requireLeaseError(t *testing.T, err, want error) {
	t.Helper()
	if (want == nil) != (err == nil) || (want != nil && !errors.Is(err, want)) {
		t.Fatalf("erro %v, esperava %v", err, want)
	}
}

func requireHolderCondition(t *testing.T, client *fakeClient) {
	t.Helper()
	if *client.updates[0].ConditionExpression != "#holder = :holder" || *client.deletes[0].ConditionExpression != "#holder = :holder" {
		t.Fatal("renovação ou liberação sem a condição do dono")
	}
}

func requireRenewedUntil(t *testing.T, client *fakeClient, until time.Time) {
	t.Helper()
	if numberOf(client.updates[0].ExpressionAttributeValues, ":until") != strconv.FormatInt(until.Unix(), 10) {
		t.Fatalf("prazo renovado %+v", client.updates[0].ExpressionAttributeValues)
	}
}

func TestFirstSlotFicaDentroDaCapacidadeEMudaComODono(t *testing.T) {
	seen := map[int]bool{}
	for _, holder := range []string{"a", "b", "c", "d", "e", "f", "g", "h"} {
		index := firstSlot(holder, 4)
		if index < 0 || index >= 4 {
			t.Fatalf("firstSlot(%q) = %d", holder, index)
		}
		seen[index] = true
	}
	if len(seen) < 2 {
		t.Fatalf("todos os donos começam na mesma vaga: %v", seen)
	}
}
