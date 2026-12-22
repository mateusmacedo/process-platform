package dynamo

import (
	"context"
	"errors"
	"reflect"
	"strconv"
	"strings"
	"testing"
	"time"

	"github.com/aws/aws-sdk-go-v2/service/dynamodb/types"

	"apps/backend/activity-worker/internal/core"
)

const (
	testTable = "process-platform-local-activity-worker"
	testKey   = "ws/run/act/1"
)

var testAt = time.Date(2026, 12, 13, 12, 0, 0, 0, time.UTC)

func doneItem() map[string]types.AttributeValue {
	return map[string]types.AttributeValue{
		attrPK:      stringValue(effectPrefix + testKey),
		attrSK:      stringValue(effectSort),
		attrState:   stringValue("done"),
		attrSentAt:  stringValue("2026-12-13T12:00:00Z"),
		attrDoneAt:  stringValue("2026-12-13T12:00:01.5Z"),
		attrSummary: stringValue("HTTP 201"),
		attrOutput:  stringValue(`{"status":201,"body":"ok"}`),
	}
}

func TestEffectsReadDevolveOEfeitoGravado(t *testing.T) {
	client := &fakeClient{item: doneItem()}

	effect, err := NewEffects(client, testTable).Read(context.Background(), testKey)

	if err != nil {
		t.Fatalf("Read: %v", err)
	}
	want := core.Effect{
		Key:    testKey,
		State:  core.EffectDone,
		SentAt: testAt,
		DoneAt: testAt.Add(1500 * time.Millisecond),
		Result: core.Result{Output: map[string]any{"status": float64(201), "body": "ok"}, Effect: core.EffectSummary{Summary: "HTTP 201"}},
	}
	if !reflect.DeepEqual(effect, want) {
		t.Fatalf("efeito %+v, esperava %+v", effect, want)
	}
	input := client.gets[0]
	if !*input.ConsistentRead || *input.TableName != testTable || stringAttr(input.Key, attrPK) != "EFFECT#"+testKey || stringAttr(input.Key, attrSK) != "EFFECT" {
		t.Fatalf("leitura %+v", input)
	}
	if client.callsWithoutTTL != 0 {
		t.Fatal("chamada ao DynamoDB sem prazo")
	}
}

func TestEffectsReadSemItemDevolveAusente(t *testing.T) {
	effect, err := NewEffects(&fakeClient{}, testTable).Read(context.Background(), testKey)

	if err != nil || effect.State != core.EffectAbsent || effect.Key != testKey {
		t.Fatalf("Read = %+v, %v", effect, err)
	}
}

func TestEffectsReadRecusaItemCorrompido(t *testing.T) {
	cases := map[string]func(item map[string]types.AttributeValue){
		"estado desconhecido": func(item map[string]types.AttributeValue) { item[attrState] = stringValue("lost") },
		"data inválida":       func(item map[string]types.AttributeValue) { item[attrSentAt] = stringValue("ontem") },
		"saída que não é JSON": func(item map[string]types.AttributeValue) {
			item[attrOutput] = stringValue("{")
		},
	}
	for name, corrupt := range cases {
		t.Run(name, func(t *testing.T) {
			item := doneItem()
			corrupt(item)

			_, err := NewEffects(&fakeClient{item: item}, testTable).Read(context.Background(), testKey)

			if err == nil || !strings.Contains(err.Error(), testKey) {
				t.Fatalf("Read = %v", err)
			}
		})
	}
}

func TestEffectsReadEmbrulhaAFalhaDaTabela(t *testing.T) {
	down := errors.New("tabela indisponível")

	_, err := NewEffects(&fakeClient{getErr: down}, testTable).Read(context.Background(), testKey)

	if !errors.Is(err, down) {
		t.Fatalf("Read = %v", err)
	}
}

func TestEffectsMarkSentGravaComACondicaoDaTentativa(t *testing.T) {
	cases := []struct {
		name          string
		allowResend   bool
		wantCondition string
	}{
		{name: "sem repetição segura", wantCondition: "attribute_not_exists(PK) OR (#state = :sent AND #attempt = :attempt)"},
		{name: "com repetição segura", allowResend: true, wantCondition: "attribute_not_exists(PK) OR #state = :sent"},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			client := &fakeClient{}

			err := NewEffects(client, testTable).MarkSent(context.Background(), core.SentMark{Key: testKey, Attempt: "a1", At: testAt, AllowResend: tc.allowResend})

			if err != nil {
				t.Fatalf("MarkSent: %v", err)
			}
			input := client.puts[0]
			if *input.ConditionExpression != tc.wantCondition {
				t.Fatalf("condição %q", *input.ConditionExpression)
			}
			item := input.Item
			wantExpires := strconv.FormatInt(testAt.Add(effectRetention).Unix(), 10)
			if stringAttr(item, attrState) != "sent" || stringAttr(item, attrAttempt) != "a1" || stringAttr(item, attrSentAt) != "2026-12-13T12:00:00Z" || numberOf(item, attrExpiresAt) != wantExpires {
				t.Fatalf("item %+v", item)
			}
		})
	}
}

func TestEffectsMarkSentTraduzAsFalhas(t *testing.T) {
	down := errors.New("tabela indisponível")
	cases := []struct {
		name string
		err  error
		want error
	}{
		{name: "condição que falha é conflito", err: conditionalFailure(), want: core.ErrEffectConflict},
		{name: "outra falha é embrulhada", err: down, want: down},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			client := &fakeClient{putErrs: []error{tc.err}}

			err := NewEffects(client, testTable).MarkSent(context.Background(), core.SentMark{Key: testKey, At: testAt})

			if !errors.Is(err, tc.want) {
				t.Fatalf("MarkSent = %v, esperava %v", err, tc.want)
			}
		})
	}
}

func TestEffectsClearSentApagaSoOEnviado(t *testing.T) {
	down := errors.New("tabela indisponível")
	cases := []struct {
		name    string
		err     error
		wantErr bool
	}{
		{name: "apaga o enviado"},
		{name: "ignora o concluído ou ausente", err: conditionalFailure()},
		{name: "embrulha outra falha", err: down, wantErr: true},
	}
	for _, tc := range cases {
		t.Run(tc.name, func(t *testing.T) {
			client := &fakeClient{deleteErr: tc.err}

			err := NewEffects(client, testTable).ClearSent(context.Background(), testKey)

			if (err != nil) != tc.wantErr {
				t.Fatalf("ClearSent = %v", err)
			}
			if *client.deletes[0].ConditionExpression != "#state = :sent" {
				t.Fatalf("condição %q", *client.deletes[0].ConditionExpression)
			}
		})
	}
}

func TestEffectsMarkDoneGravaASaidaEOResumo(t *testing.T) {
	client := &fakeClient{}
	result := core.Result{Output: map[string]any{"status": 201}, Effect: core.EffectSummary{Summary: "HTTP 201"}}

	err := NewEffects(client, testTable).MarkDone(context.Background(), testKey, result, testAt)

	if err != nil {
		t.Fatalf("MarkDone: %v", err)
	}
	values := client.updates[0].ExpressionAttributeValues
	if stringAttr(values, ":done") != "done" || stringAttr(values, ":output") != `{"status":201}` || stringAttr(values, ":summary") != "HTTP 201" {
		t.Fatalf("valores %+v", values)
	}
}

func TestEffectsMarkDoneDevolveAsFalhas(t *testing.T) {
	down := errors.New("tabela indisponível")
	if err := NewEffects(&fakeClient{updateErr: down}, testTable).MarkDone(context.Background(), testKey, core.Result{}, testAt); !errors.Is(err, down) {
		t.Fatalf("MarkDone = %v", err)
	}
	unencodable := core.Result{Output: map[string]any{"canal": make(chan int)}}
	client := &fakeClient{}
	if err := NewEffects(client, testTable).MarkDone(context.Background(), testKey, unencodable, testAt); err == nil || len(client.updates) != 0 {
		t.Fatalf("MarkDone com saída sem JSON = %v", err)
	}
}
