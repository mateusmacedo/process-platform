package main

import (
	"io"
	"log/slog"
	"net/http"
	"strconv"
)

// askAgainTransport repete uma vez a leitura que o serviço não chegou a
// responder: a conexão que falhou e o 502, o 503 e o 504 de quem está na frente
// dele.
//
// WHY: a instância que cai segue alguns segundos na lista do balanceador, e o
// pedido seguinte vai para outra. Só o GET: uma escrita sem resposta pode ter
// sido gravada. As duas tentativas cabem no prazo do http.Client, que vale para a
// chamada inteira.
type askAgainTransport struct {
	next    http.RoundTripper
	service string
}

func (t askAgainTransport) RoundTrip(request *http.Request) (*http.Response, error) {
	response, err := t.next.RoundTrip(request)
	reason := unansweredReason(request, response, err)
	if reason == "" {
		return response, err
	}
	if response != nil {
		discard(response.Body)
	}
	slog.WarnContext(request.Context(), "read_query_asked_again", "service", t.service, "reason", reason)
	return t.next.RoundTrip(request)
}

// unansweredReason diz por que a leitura fica sem resposta, ou vazio quando ela
// não deve ser repetida. Com o prazo da chamada vencido, não há tempo para outra.
func unansweredReason(request *http.Request, response *http.Response, err error) string {
	if request.Method != http.MethodGet || request.Context().Err() != nil {
		return ""
	}
	if err != nil {
		return "connection"
	}
	switch response.StatusCode {
	case http.StatusBadGateway, http.StatusServiceUnavailable, http.StatusGatewayTimeout:
		return "status_" + strconv.Itoa(response.StatusCode)
	default:
		return ""
	}
}

const maxDiscardedBytes = 1 << 16

// WHY: o corpo lido até o fim devolve a conexão para o próximo pedido, e o teto
// impede que uma resposta sem fim prenda a segunda tentativa. A falha ao ler ou
// fechar não muda nada: a resposta já foi descartada.
func discard(body io.ReadCloser) {
	_, _ = io.CopyN(io.Discard, body, maxDiscardedBytes)
	_ = body.Close()
}

func askingAgain(service string, client *http.Client) *http.Client {
	next := client.Transport
	if next == nil {
		next = http.DefaultTransport
	}
	repeating := *client
	repeating.Transport = askAgainTransport{next: next, service: service}
	return &repeating
}
