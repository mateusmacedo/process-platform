package outbound

import (
	"net/url"
	"regexp"
	"strings"

	"apps/backend/activity-worker/internal/core"
)

// headerName casa o token de nome de cabeçalho da RFC 9110.
var headerName = regexp.MustCompile("^[!#$%&'*+.^_`|~0-9A-Za-z-]+$")

// ValidHeaderName diz se o texto serve de nome de cabeçalho.
func ValidHeaderName(name string) bool {
	return headerName.MatchString(name)
}

// ValidHeaders diz se os cabeçalhos que a conexão escreve têm nome válido.
func ValidHeaders(connection core.Connection) bool {
	for _, name := range []string{connection.AuthHeader, connection.IdempotencyHeader} {
		if name != "" && !ValidHeaderName(name) {
			return false
		}
	}
	return true
}

// Target junta o caminho da entrada ao destino da conexão. O caminho não
// troca o host nem sai do caminho base do destino.
func Target(destination, path string) (string, error) {
	base, err := destinationURL(destination)
	if err != nil {
		return "", err
	}
	relative, err := url.Parse(path)
	if err != nil || !relativePath(relative) {
		return "", Refused(CodeInvalidInput, "O caminho da requisição HTTP deve começar com / e ficar dentro do destino da conexão.", nil)
	}
	target := base.JoinPath(relative.EscapedPath())
	target.RawQuery = joinQuery(base.RawQuery, relative.RawQuery)
	return target.String(), nil
}

// Endpoint é o endereço do serviço que atende tudo num lugar só, como o SOAP: o
// destino da conexão como foi escrito, sem barra nem caminho a mais.
func Endpoint(destination string) (string, error) {
	endpoint, err := destinationURL(destination)
	if err != nil {
		return "", err
	}
	return endpoint.String(), nil
}

// destinationURL lê o destino da conexão.
//
// WHY: o erro do url.Parse cita o texto inteiro, que pode levar token na
// query; ele não vira causa, para não chegar ao log.
func destinationURL(destination string) (*url.URL, error) {
	parsed, err := url.Parse(destination)
	if err != nil || (parsed.Scheme != "http" && parsed.Scheme != "https") || parsed.Host == "" || parsed.User != nil {
		return nil, Refused(CodeInvalidDestination, invalidDestinationMessage, nil)
	}
	return parsed, nil
}

func relativePath(relative *url.URL) bool {
	if relative.Scheme != "" || relative.Host != "" || relative.User != nil || relative.Fragment != "" {
		return false
	}
	if !strings.HasPrefix(relative.Path, "/") || strings.HasPrefix(relative.Path, "//") {
		return false
	}
	for _, segment := range strings.Split(relative.Path, "/") {
		if segment == ".." {
			return false
		}
	}
	return true
}

func joinQuery(base, extra string) string {
	switch {
	case base == "":
		return extra
	case extra == "":
		return base
	default:
		return base + "&" + extra
	}
}
