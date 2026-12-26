package soapcall

import (
	"encoding/xml"
	"mime"
	"net/http"
	"slices"
	"strconv"
	"strings"

	"apps/backend/activity-worker/internal/outbound"
)

// contentType é o do envelope; a versão 1.2 leva a ação aqui.
func (l layout) contentType() string {
	if l.version == version11 {
		return "text/xml; charset=utf-8"
	}
	parameters := map[string]string{"charset": "utf-8"}
	if l.action != "" {
		parameters["action"] = l.action
	}
	return mime.FormatMediaType("application/soap+xml", parameters)
}

// actionHeader é o cabeçalho da ação da versão 1.1, que o serviço exige mesmo
// na operação sem ação.
func (l layout) actionHeader() http.Header {
	if l.version == version12 {
		return nil
	}
	header := http.Header{}
	header.Set("SOAPAction", `"`+l.action+`"`)
	return header
}

// envelope escreve a chamada com os valores da entrada, já conferidos contra os
// campos da operação. O campo sem valor não vai.
func (l layout) envelope(input map[string]any) (string, error) {
	members, err := memberTokens("", l.input.members, input)
	if err != nil {
		return "", err
	}
	namespace := envelopeNamespaces[l.version]
	body := wrap(xml.Name{Space: namespace, Local: "Body"}, wrap(l.input.name, members))
	return encode(wrap(xml.Name{Space: namespace, Local: "Envelope"}, body))
}

func encode(tokens []xml.Token) (string, error) {
	var written strings.Builder
	written.WriteString(xml.Header)
	encoder := xml.NewEncoder(&written)
	for _, token := range tokens {
		if err := encoder.EncodeToken(token); err != nil {
			return "", outbound.InvalidOperation()
		}
	}
	if err := encoder.Close(); err != nil {
		return "", outbound.InvalidOperation()
	}
	return written.String(), nil
}

// wrap põe o conteúdo dentro do elemento.
//
// WHY: a encoding/xml só declara o espaço de nomes que não é vazio; sem o
// xmlns="", o elemento que não tem nenhum herdaria o do elemento de fora.
func wrap(name xml.Name, content []xml.Token) []xml.Token {
	start := xml.StartElement{Name: name}
	if name.Space == "" {
		start.Attr = []xml.Attr{{Name: xml.Name{Local: "xmlns"}}}
	}
	return slices.Concat([]xml.Token{start}, content, []xml.Token{start.End()})
}

func memberTokens(prefix string, members []element, values map[string]any) ([]xml.Token, error) {
	var tokens []xml.Token
	for _, member := range members {
		written, err := member.tokens(prefix+member.field.Name, values[member.field.Name])
		if err != nil {
			return nil, err
		}
		tokens = append(tokens, written...)
	}
	return tokens, nil
}

// tokens escreve o elemento do campo, repetido em cada item quando ele é uma
// lista.
func (e element) tokens(path string, value any) ([]xml.Token, error) {
	items, isList := value.([]any)
	if !isList {
		return e.single(path, value)
	}
	var tokens []xml.Token
	for index, item := range items {
		written, err := e.single(path+"["+strconv.Itoa(index)+"]", item)
		if err != nil {
			return nil, err
		}
		tokens = append(tokens, written...)
	}
	return tokens, nil
}

func (e element) single(path string, value any) ([]xml.Token, error) {
	if value == nil {
		return nil, nil
	}
	if object, isObject := value.(map[string]any); isObject {
		inside, err := memberTokens(path+".", e.members, object)
		if err != nil {
			return nil, err
		}
		return wrap(e.name, inside), nil
	}
	text := outbound.PlainText(value)
	if !validText(text) {
		return nil, outbound.InvalidValue(path)
	}
	return wrap(e.name, []xml.Token{xml.CharData(text)}), nil
}
