package oidc

import (
	"net/http"
	"net/url"
)

// backchannelTransport troca a origem das requisições que o servidor faz ao
// emissor.
//
// WHY: dentro da Lambda do Floci, o endereço público do provedor
// (`localhost:4566`) é o próprio container. O navegador continua usando o
// endereço público, e as bibliotecas continuam vendo o emissor que os tokens
// trazem; só o caminho da rede muda.
type backchannelTransport struct {
	next     http.RoundTripper
	public   *url.URL
	internal *url.URL
}

func (t backchannelTransport) RoundTrip(request *http.Request) (*http.Response, error) {
	if request.URL.Host != t.public.Host {
		return t.next.RoundTrip(request)
	}
	redirected := request.Clone(request.Context())
	redirected.URL.Scheme = t.internal.Scheme
	redirected.URL.Host = t.internal.Host
	redirected.Host = t.internal.Host
	return t.next.RoundTrip(redirected)
}

// NOTE: sem BackchannelBaseURL, ou com um endereço que não se lê, o cliente
// volta como veio; a configuração é validada na partida, antes daqui.
func withBackchannel(client *http.Client, config Config) *http.Client {
	if config.BackchannelBaseURL == "" {
		return client
	}
	public, publicError := url.Parse(config.Issuer)
	internal, internalError := url.Parse(config.BackchannelBaseURL)
	if publicError != nil || internalError != nil {
		return client
	}

	next := client.Transport
	if next == nil {
		next = http.DefaultTransport
	}
	redirecting := *client
	redirecting.Transport = backchannelTransport{next: next, public: public, internal: internal}
	return &redirecting
}
