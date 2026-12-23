package core

import (
	"net/url"
	"regexp"
	"slices"
	"strings"
	"unicode"
	"unicode/utf8"
)

const (
	maxCheckPath  = 200
	maxCheckValue = 200
)

// valuePlaceholder é o lugar do valor no caminho da conferência.
const valuePlaceholder = "{valor}"

const parentDir = ".."

// checkID é o formato dos ids do pedido.
//
// WHY: eles entram na chave da tabela, onde "#" separa as partes.
var checkID = regexp.MustCompile(`^[A-Za-z0-9_-]{1,64}$`)

var checkPathChars = regexp.MustCompile(`^[A-Za-z0-9\-._~!$&'()*+,;=:@/?{}]*$`)

// ValidCheckPath diz se o caminho serve à conferência: relativo, com um só
// lugar do valor, que ocupa um segmento inteiro ou o valor inteiro de um
// parâmetro (ADR 0054).
//
// INVARIANT: o caminho não troca de host nem sobe de pasta.
func ValidCheckPath(path string) bool {
	if len(path) > maxCheckPath || !strings.HasPrefix(path, "/") || !checkPathChars.MatchString(path) {
		return false
	}
	if strings.Contains(path, parentDir) || !hasOnePlaceholder(path) {
		return false
	}
	route, query, hasQuery := strings.Cut(path, "?")
	if strings.Contains(query, "?") || hasEmptySegment(route) {
		return false
	}
	return placeholderSegment(route) || hasQuery && placeholderParameter(query)
}

func hasOnePlaceholder(path string) bool {
	before, after, found := strings.Cut(path, valuePlaceholder)
	return found && !strings.ContainsAny(before+after, "{}")
}

func hasEmptySegment(route string) bool {
	if route == "/" {
		return false
	}
	for _, segment := range strings.Split(route[1:], "/") {
		if segment == "" {
			return true
		}
	}
	return false
}

func placeholderSegment(route string) bool {
	for _, segment := range strings.Split(route, "/") {
		if segment == valuePlaceholder {
			return true
		}
	}
	return false
}

func placeholderParameter(query string) bool {
	for _, parameter := range strings.Split(query, "&") {
		name, value, found := strings.Cut(parameter, "=")
		if found && name != "" && value == valuePlaceholder {
			return true
		}
	}
	return false
}

// FillCheckPath põe o valor codificado no lugar dele no caminho; ok é falso
// quando o valor não pode ir à API e é recusado sem chamada.
//
// WHY: o destino pode decodificar o valor antes de resolver o caminho. Aí o
// ".." subiria de pasta, e a barra solta no começo, no fim ou repetida levaria
// a outro recurso. No parâmetro, a barra é só texto.
func FillCheckPath(path, value string) (string, bool) {
	if value == "." || climbsPath(value) || strings.ContainsFunc(value, unicode.IsControl) || !utf8.ValidString(value) {
		return "", false
	}
	route, _, _ := strings.Cut(path, "?")
	if placeholderSegment(route) && hasLooseSlash(value) {
		return "", false
	}
	encoded := strings.ReplaceAll(url.QueryEscape(value), "+", "%20")
	return strings.Replace(path, valuePlaceholder, encoded, 1), true
}

// climbsPath diz se o valor tem ".." como veio ou depois de decodificado.
func climbsPath(value string) bool {
	if strings.Contains(value, parentDir) {
		return true
	}
	decoded, err := url.PathUnescape(value)
	return err == nil && strings.Contains(decoded, parentDir)
}

func hasLooseSlash(value string) bool {
	return slices.Contains(strings.Split(value, "/"), "")
}
