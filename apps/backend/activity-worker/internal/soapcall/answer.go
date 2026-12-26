package soapcall

import (
	"bytes"
	"encoding/xml"
	"net/http"
	"regexp"
	"strconv"
	"strings"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

const (
	codeFault    = "soap_fault"
	faultMessage = "O serviço recusou a operação com um Fault."
	xmlSpace     = " \t\r\n"
)

// decimalText casa o número do XML Schema.
//
// WHY: o strconv aceita também "0x1p4", "Inf" e "NaN", que não são valores que
// um campo do processo guarde.
var decimalText = regexp.MustCompile(`^[+-]?(\d+(\.\d*)?|\.\d+)([eE][+-]?\d+)?$`)

// zonedDay casa a data com fuso do XML Schema ("2026-12-26-03:00").
var zonedDay = regexp.MustCompile(`^(\d{4}-\d{2}-\d{2})(Z|[+-]\d{2}:\d{2})$`)

// readAnswer devolve só os campos que a operação declara, ou a falha que a
// resposta diz.
//
// WHY: o corpo é lido antes de olhar o estado, porque o SOAP 1.1 manda o Fault
// com HTTP 500. O 429 vem antes, porque nele o serviço adiou a chamada.
func (l layout) readAnswer(response *http.Response) (map[string]any, error) {
	if response.StatusCode == http.StatusTooManyRequests {
		return nil, outbound.AnswerFailure(response.StatusCode)
	}
	content, readFailure := outbound.ReadResponse(response.Body)
	body := soapBody(content, response.Header.Get("Content-Type"))
	if fault := faultIn(body); fault != nil {
		return nil, l.faultFailure(fault)
	}
	if failure := outbound.AnswerFailure(response.StatusCode); failure != nil {
		return nil, failure
	}
	if readFailure != nil {
		return nil, readFailure
	}
	if l.output == nil && len(bytes.TrimSpace(content)) == 0 {
		return map[string]any{}, nil
	}
	if body == nil {
		return nil, unreadable("não é um envelope SOAP.")
	}
	return l.readOutput(body)
}

func (l layout) readOutput(body *node) (map[string]any, error) {
	if l.output == nil {
		return map[string]any{}, nil
	}
	answer := body.child(l.output.name)
	if answer == nil {
		return nil, unreadable("não traz o elemento que o contrato diz.")
	}
	return outbound.DeclaredOutput(l.outputFields, readMembers(l.output.members, answer))
}

func unreadable(reason string) error {
	return outbound.Unanswered(outbound.CodeResponseInvalid, "O serviço respondeu com sucesso, mas a resposta "+reason+outbound.CallsAgain, nil)
}

func faultIn(body *node) *node {
	if body == nil {
		return nil
	}
	return body.child(xml.Name{Space: body.name.Space, Local: "Fault"})
}

// faultFailure é a recusa definitiva do serviço, com o código do erro do
// processo quando o detalhe é um dos declarados. O texto do Fault fica fora
// dela.
func (l layout) faultFailure(fault *node) error {
	code := l.declaredFault(fault)
	if code == "" {
		return outbound.Refused(codeFault, faultMessage, nil)
	}
	failure := outbound.Refused(outbound.CodeOperationError, faultMessage, nil)
	failure.DeclaredCode = code
	return failure
}

func (l layout) declaredFault(fault *node) string {
	for _, declared := range l.faults {
		if detailOf(fault).child(xmlName(declared.Element)) != nil {
			return declared.Code
		}
	}
	return ""
}

// detailOf acha o detalhe, "detail" no SOAP 1.1 e "Detail" no 1.2.
func detailOf(fault *node) *node {
	for _, child := range fault.children {
		if strings.EqualFold(child.name.Local, "detail") {
			return child
		}
	}
	return nil
}

func readMembers(members []element, parent *node) map[string]any {
	values := make(map[string]any, len(members))
	for _, member := range members {
		values[member.field.Name] = member.read(parent.named(member.name))
	}
	return values
}

// read devolve o valor do campo. O elemento repetido onde o contrato diz um só
// volta como lista, e a conferência da saída o recusa.
func (e element) read(found []*node) any {
	items := make([]any, 0, len(found))
	for _, item := range found {
		items = append(items, e.readOne(item))
	}
	if e.field.Type == core.FieldList || len(items) > 1 {
		return items
	}
	if len(items) == 0 {
		return nil
	}
	return items[0]
}

// readOne devolve nil no elemento sem valor. O elemento com outros dentro, onde
// o contrato diz um valor simples, volta como objeto, e a conferência da saída
// o recusa.
func (e element) readOne(found *node) any {
	kind := e.field.Type
	if kind == core.FieldList {
		kind = e.field.Item.Type
	}
	if found.isNil {
		return nil
	}
	if kind == core.FieldObject || len(found.children) > 0 {
		return readMembers(e.members, found)
	}
	return plainValue(kind, string(found.text))
}

// plainValue converte o texto do elemento no valor do tipo; o que não se
// converte volta como texto, e a conferência da saída o recusa.
func plainValue(kind core.FieldType, text string) any {
	if kind == core.FieldText {
		return text
	}
	trimmed := strings.Trim(text, xmlSpace)
	if trimmed == "" {
		return nil
	}
	switch kind {
	case core.FieldNumber:
		return numberValue(trimmed)
	case core.FieldBoolean:
		return booleanValue(trimmed)
	case core.FieldDate:
		return zonedDay.ReplaceAllString(trimmed, "$1")
	default:
		return trimmed
	}
}

func numberValue(text string) any {
	number, err := strconv.ParseFloat(text, 64)
	if err != nil || !decimalText.MatchString(text) {
		return text
	}
	return number
}

func booleanValue(text string) any {
	switch text {
	case "true", "1":
		return true
	case "false", "0":
		return false
	default:
		return text
	}
}
