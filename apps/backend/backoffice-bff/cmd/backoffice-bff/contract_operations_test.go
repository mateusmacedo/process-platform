package main

import (
	"bufio"
	"os"
	"regexp"
	"slices"
	"strings"
	"testing"
)

var (
	contractPathLine   = regexp.MustCompile(`^  (/\S+):$`)
	contractMethodLine = regexp.MustCompile(`^    (get|post|put|patch|delete):$`)
	routeParameter     = regexp.MustCompile(`\{([^}]+)\}`)
)

func samplePath(pattern string) (method, path string) {
	method, path, _ = strings.Cut(pattern, " ")
	return method, routeParameter.ReplaceAllString(path, "$1-1")
}

// contractOperations lê as operações de um OpenAPI no formato de uma rota do
// BFF: o método e o caminho do serviço sob o prefixo do painel.
func contractOperations(t *testing.T, contractPath string) []string {
	t.Helper()
	file, err := os.Open(contractPath)
	if err != nil {
		t.Fatalf("contrato %s ilegível: %v", contractPath, err)
	}
	t.Cleanup(func() { _ = file.Close() })

	scanner := bufio.NewScanner(file)
	scanner.Buffer(make([]byte, 0, 64<<10), 1<<20)
	var operations []string
	inPaths, path := false, ""
	for scanner.Scan() {
		line := scanner.Text()
		if line == "paths:" {
			inPaths = true
			continue
		}
		if !inPaths {
			continue
		}
		if isTopLevelKey(line) {
			break
		}
		if match := contractPathLine.FindStringSubmatch(line); match != nil {
			path = match[1]
		}
		if match := contractMethodLine.FindStringSubmatch(line); match != nil {
			operations = append(operations, strings.ToUpper(match[1])+" "+panelAPIPrefix+path)
		}
	}
	if err := scanner.Err(); err != nil {
		t.Fatalf("contrato %s ilegível: %v", contractPath, err)
	}
	return operations
}

func isTopLevelKey(line string) bool {
	return line != "" && line[0] != ' '
}

// WHY: o registro de mudanças tem o mesmo caminho no board, no run e no task, e
// o ServeMux não registra o mesmo padrão duas vezes; o painel não o chama,
// porque o canal de tempo real o lê direto de cada dono (ADR 0045).
const changeLogOperation = "GET " + panelAPIPrefix + "/v1/workspaces/{workspaceId}/changes"

// relayedOperations tira do contrato as operações que o BFF deixa fora do
// repasse de propósito; a exclusão que o contrato não tem mais falha o teste.
func relayedOperations(t *testing.T, contract []string, outsideRelay ...string) []string {
	t.Helper()
	relayed := slices.Clone(contract)
	for _, excluded := range outsideRelay {
		if !slices.Contains(contract, excluded) {
			t.Errorf("a operação %q fica fora do repasse, mas não está mais no contrato", excluded)
		}
		relayed = slices.DeleteFunc(relayed, func(operation string) bool { return operation == excluded })
	}
	return relayed
}
