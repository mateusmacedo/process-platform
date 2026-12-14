package dynamo

import (
	"context"
	"errors"
	"strconv"
	"testing"
	"time"

	"apps/backend/activity-worker/internal/core"
)

func testRateClaim() core.RateClaim {
	return core.RateClaim{WorkspaceID: "ws", ConnectionID: "c1", Window: testAt.Truncate(time.Minute), Limit: 60}
}

func TestRatesTakeSomaAChamadaNaJanelaDoMinuto(t *testing.T) {
	client := &fakeClient{}
	claim := testRateClaim()

	taken, err := NewRates(client, testTable).Take(context.Background(), claim)

	if err != nil || !taken {
		t.Fatalf("Take = %v, %v", taken, err)
	}
	input := client.updates[0]
	window := strconv.FormatInt(claim.Window.Unix(), 10)
	if stringAttr(input.Key, attrPK) != "RATE#ws#c1" || stringAttr(input.Key, attrSK) != window {
		t.Fatalf("chave %+v", input.Key)
	}
	if *input.UpdateExpression != "SET #count = if_not_exists(#count, :zero) + :one, #expiresAt = :expiresAt" {
		t.Fatalf("atualização %q", *input.UpdateExpression)
	}
	if *input.ConditionExpression != "attribute_not_exists(PK) OR #count < :limit" {
		t.Fatalf("condição %q", *input.ConditionExpression)
	}
	values := input.ExpressionAttributeValues
	if numberOf(values, ":limit") != "60" || numberOf(values, ":expiresAt") != strconv.FormatInt(claim.Window.Add(2*time.Minute).Unix(), 10) {
		t.Fatalf("valores %+v", values)
	}
	if client.callsWithoutTTL != 0 {
		t.Fatal("chamada ao DynamoDB sem prazo")
	}
}

func TestRatesTakeComAJanelaCheia(t *testing.T) {
	client := &fakeClient{updateErr: conditionalFailure()}

	taken, err := NewRates(client, testTable).Take(context.Background(), testRateClaim())

	if err != nil || taken {
		t.Fatalf("Take = %v, %v", taken, err)
	}
}

func TestRatesTakeComATabelaIndisponivel(t *testing.T) {
	down := errors.New("tabela indisponível")

	taken, err := NewRates(&fakeClient{updateErr: down}, testTable).Take(context.Background(), testRateClaim())

	if taken || !errors.Is(err, down) {
		t.Fatalf("Take = %v, %v", taken, err)
	}
}
