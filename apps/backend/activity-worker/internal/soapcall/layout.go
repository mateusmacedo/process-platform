package soapcall

import (
	"encoding/xml"
	"regexp"
	"slices"
	"strings"
	"unicode/utf8"

	"apps/backend/activity-worker/internal/core"
	"apps/backend/activity-worker/internal/outbound"
)

const (
	version11 = "1.1"
	version12 = "1.2"
)

// envelopeNamespaces tem o espaço de nomes do envelope de cada versão.
var envelopeNamespaces = map[string]string{
	version11: "http://schemas.xmlsoap.org/soap/envelope/",
	version12: "http://www.w3.org/2003/05/soap-envelope",
}

// elementName casa o nome de elemento sem prefixo.
//
// WHY: a encoding/xml escreve o nome do elemento sem escapar; sem esta
// conferência, um nome com ">" poria no envelope um elemento que o contrato não
// tem.
var elementName = regexp.MustCompile(`^[\p{L}_][\p{L}\p{M}\p{N}._-]*$`)

// plainAction casa a ação que cabe entre aspas num cabeçalho HTTP.
var plainAction = regexp.MustCompile(`^[ !#-\[\]-~]*$`)

// layout é o vínculo SOAP já conferido, com os campos postos na árvore de
// elementos do envelope.
type layout struct {
	version      string
	action       string
	input        message
	output       *message
	outputFields []core.OperationField
	faults       []core.SOAPFault
}

// message é o elemento do corpo do envelope com os dos campos.
type message struct {
	name    xml.Name
	members []element
}

// element é o elemento de um campo; members são os de dentro do objeto ou do
// item da lista.
type element struct {
	name    xml.Name
	field   core.OperationField
	members []element
}

// layoutOf confere o vínculo de novo, mesmo depois da publicação; false é o
// contrato que o conector não sabe chamar.
func layoutOf(request core.Request) (layout, bool) {
	operation := request.Operation
	if operation == nil || operation.SOAP == nil || operation.HTTP != nil || !outbound.ValidHeaders(request.Connection) {
		return layout{}, false
	}
	binding := operation.SOAP
	if envelopeNamespaces[binding.Version] == "" || !plainAction.MatchString(binding.Action) {
		return layout{}, false
	}
	input, known := messageOf(binding.Input, operation.Input)
	if !known {
		return layout{}, false
	}
	output, known := outputOf(binding.Output, operation.Output)
	if !known {
		return layout{}, false
	}
	return layout{
		version: binding.Version, action: binding.Action, input: input,
		output: output, outputFields: operation.Output, faults: binding.Faults,
	}, true
}

// outputOf devolve nil na operação que não responde, que não pode declarar
// campos de saída.
func outputOf(declared *core.SOAPMessage, fields []core.OperationField) (*message, bool) {
	if declared == nil {
		return nil, len(fields) == 0
	}
	output, known := messageOf(*declared, fields)
	return &output, known
}

func messageOf(declared core.SOAPMessage, fields []core.OperationField) (message, bool) {
	if !validName(declared.Element) {
		return message{}, false
	}
	remaining := partReader{parts: declared.Parts}
	members, known := remaining.members("", fields)
	if !known || len(remaining.parts) > 0 {
		return message{}, false
	}
	return message{name: xmlName(declared.Element), members: members}, true
}

// partReader consome as partes na ordem do envelope.
type partReader struct {
	parts []core.SOAPPart
}

// members lê as partes dos campos de um nível, cada uma seguida das de dentro
// dela. É false quando um campo fica sem parte ou quando uma parte não é de
// campo nenhum.
func (r *partReader) members(prefix string, fields []core.OperationField) ([]element, bool) {
	missing := slices.Clone(fields)
	var found []element
	for len(r.parts) > 0 && strings.HasPrefix(r.parts[0].Path, prefix) {
		part := r.parts[0]
		at := slices.IndexFunc(missing, func(field core.OperationField) bool { return prefix+field.Name == part.Path })
		if at < 0 || !validName(part.ElementName) {
			return nil, false
		}
		field := missing[at]
		missing = slices.Delete(missing, at, at+1)
		r.parts = r.parts[1:]
		inside, known := r.members(part.Path+".", innerFields(field))
		if !known {
			return nil, false
		}
		found = append(found, element{name: xmlName(part.ElementName), field: field, members: inside})
	}
	return found, len(missing) == 0
}

// innerFields são os campos de dentro do objeto ou de cada item da lista.
func innerFields(field core.OperationField) []core.OperationField {
	if field.Type == core.FieldList {
		return field.Item.Fields
	}
	return field.Fields
}

func validName(name core.ElementName) bool {
	return elementName.MatchString(name.Name) && validText(name.Namespace)
}

func xmlName(name core.ElementName) xml.Name {
	return xml.Name{Space: name.Namespace, Local: name.Name}
}

// validText diz se o texto cabe num documento XML 1.0.
//
// WHY: a encoding/xml troca o caractere que não cabe por U+FFFD, e o serviço
// receberia um valor que ninguém escreveu.
func validText(text string) bool {
	return utf8.ValidString(text) && !strings.ContainsFunc(text, outsideXML)
}

func outsideXML(char rune) bool {
	isControl := char < 0x20 && char != '\t' && char != '\n' && char != '\r'
	return isControl || char == 0xFFFE || char == 0xFFFF
}
