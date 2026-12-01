package main

import "net/http"

// WHY: com o mesmo X-Request-Id, os logs do BFF e do serviço chamado se ligam
// por uma busca só; o id vem do contexto, e os adaptadores não conhecem o
// cabeçalho. Um RoundTripper não altera a requisição recebida: vai uma cópia.
type requestIDTransport struct {
	next http.RoundTripper
}

func (t requestIDTransport) RoundTrip(request *http.Request) (*http.Response, error) {
	id := requestIDFrom(request.Context())
	if id == "" {
		return t.next.RoundTrip(request)
	}
	forwarded := request.Clone(request.Context())
	forwarded.Header.Set(requestIDHeader, id)
	return t.next.RoundTrip(forwarded)
}

func forwardingRequestID(client *http.Client) *http.Client {
	next := client.Transport
	if next == nil {
		next = http.DefaultTransport
	}
	forwarding := *client
	forwarding.Transport = requestIDTransport{next: next}
	return &forwarding
}
