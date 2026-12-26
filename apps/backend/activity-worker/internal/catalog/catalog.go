// Package catalog é o adaptador do catálogo de atividades embutido no worker:
// lê as entradas de packages/contracts/activities, copiadas para entries/
// pelo alvo contracts:sync-go, e valida a entrada de cada versão pelo esquema
// dela.
package catalog

import (
	"embed"
	"encoding/json"
	"errors"
	"fmt"
	"io/fs"
	"regexp"
	"sort"
	"strconv"
	"time"

	"apps/backend/activity-worker/internal/core"
)

//go:embed entries/*.json
var embedded embed.FS

const entriesDir = "entries"

// entryFile casa o arquivo de uma versão, <name>.v<version>.json; o
// meta-esquema e outros arquivos da pasta ficam de fora.
var entryFile = regexp.MustCompile(`^([a-z][a-z0-9-]*(?:\.[a-z][a-z0-9-]*)*)\.v([1-9][0-9]*)\.json$`)

// Catalog implementa core.Catalog sobre as entradas lidas na partida.
type Catalog struct {
	types map[core.ActivityRef]core.ActivityType
	refs  []core.ActivityRef
}

// Load lê as entradas embutidas no binário.
func Load() (*Catalog, error) {
	entries, err := fs.Sub(embedded, entriesDir)
	if err != nil {
		return nil, fmt.Errorf("catálogo: %w", err)
	}
	return Parse(entries)
}

// Parse lê as entradas da raiz de fsys e falha se alguma é inválida ou se não
// há nenhuma, para o worker não subir com o catálogo quebrado.
func Parse(fsys fs.FS) (*Catalog, error) {
	names, err := fs.Glob(fsys, "*.json")
	if err != nil {
		return nil, fmt.Errorf("catálogo: %w", err)
	}
	catalog := &Catalog{types: map[core.ActivityRef]core.ActivityType{}}
	var problems []error
	for _, name := range names {
		activity, isEntry, err := parseFile(fsys, name)
		if err != nil {
			problems = append(problems, err)
			continue
		}
		if !isEntry {
			continue
		}
		catalog.types[activity.Ref] = activity
		catalog.refs = append(catalog.refs, activity.Ref)
	}
	if err := errors.Join(problems...); err != nil {
		return nil, err
	}
	if len(catalog.refs) == 0 {
		return nil, errors.New("catálogo: nenhuma entrada <nome>.v<versão>.json (rode pnpm nx run contracts:sync-go)")
	}
	sort.Slice(catalog.refs, func(i, j int) bool {
		return catalog.refs[i].TaskName() < catalog.refs[j].TaskName()
	})
	return catalog, nil
}

// Find devolve a versão pedida do catálogo.
func (c *Catalog) Find(ref core.ActivityRef) (core.ActivityType, bool) {
	activity, found := c.types[ref]
	return activity, found
}

// Refs devolve todas as versões, em ordem de nome, numa cópia.
func (c *Catalog) Refs() []core.ActivityRef {
	return append([]core.ActivityRef(nil), c.refs...)
}

// entry é o formato da entrada em packages/contracts/activities, no que o
// worker usa; o resto (retry, output) é do interpretador e do painel.
type entry struct {
	Name             string          `json:"name"`
	Version          int             `json:"version"`
	Title            string          `json:"title"`
	Category         string          `json:"category"`
	ConnectionType   string          `json:"connectionType"`
	Profile          string          `json:"profile"`
	SafeToRepeat     bool            `json:"safeToRepeat"`
	Contract         string          `json:"contract"`
	TimeoutSeconds   int             `json:"timeoutSeconds"`
	HeartbeatSeconds int             `json:"heartbeatSeconds"`
	Input            json.RawMessage `json:"input"`
}

// parseFile lê o arquivo quando o nome é de uma entrada; isEntry é false para
// os demais arquivos da pasta.
func parseFile(fsys fs.FS, name string) (activity core.ActivityType, isEntry bool, err error) {
	match := entryFile.FindStringSubmatch(name)
	if match == nil {
		return core.ActivityType{}, false, nil
	}
	version, err := strconv.Atoi(match[2])
	if err != nil {
		return core.ActivityType{}, true, fmt.Errorf("catálogo %s: versão: %w", name, err)
	}
	activity, err = parseEntry(fsys, name, core.ActivityRef{Name: match[1], Version: version})
	return activity, true, err
}

func parseEntry(fsys fs.FS, name string, ref core.ActivityRef) (core.ActivityType, error) {
	raw, err := fs.ReadFile(fsys, name)
	if err != nil {
		return core.ActivityType{}, fmt.Errorf("catálogo %s: %w", name, err)
	}
	var decoded entry
	if err := json.Unmarshal(raw, &decoded); err != nil {
		return core.ActivityType{}, fmt.Errorf("catálogo %s: %w", name, err)
	}
	if err := checkEntry(decoded, ref); err != nil {
		return core.ActivityType{}, fmt.Errorf("catálogo %s: %w", name, err)
	}
	input, err := compileInput(ref, decoded.Input)
	if err != nil {
		return core.ActivityType{}, fmt.Errorf("catálogo %s: %w", name, err)
	}
	return core.ActivityType{
		Ref:            ref,
		Title:          decoded.Title,
		Category:       core.Category(decoded.Category),
		ConnectionType: core.ConnectionType(decoded.ConnectionType),
		Profile:        decoded.Profile,
		SafeToRepeat:   decoded.SafeToRepeat,
		ByOperation:    decoded.Contract == operationContract,
		Timeout:        time.Duration(decoded.TimeoutSeconds) * time.Second,
		Heartbeat:      time.Duration(decoded.HeartbeatSeconds) * time.Second,
		Input:          input,
	}, nil
}

// operationContract é o contract da entrada cuja entrada, saída e erros vêm da
// operação do pedido; sem o membro, eles são os do catálogo.
const operationContract = "operation"

var (
	knownCategories      = map[string]bool{string(core.CategoryRequest): true, string(core.CategoryMessage): true}
	knownConnectionTypes = map[string]bool{string(core.ConnectionHTTP): true, string(core.ConnectionEmail): true}
)

// checkEntry confere o que o worker usa da entrada; o formato completo é
// conferido pelo meta-esquema no alvo validate do contracts.
func checkEntry(decoded entry, ref core.ActivityRef) error {
	var problems []error
	if decoded.Name != ref.Name || decoded.Version != ref.Version {
		problems = append(problems, fmt.Errorf("name e version (%s.v%d) diferentes do nome do arquivo", decoded.Name, decoded.Version))
	}
	if decoded.Title == "" {
		problems = append(problems, errors.New("title vazio"))
	}
	if !knownCategories[decoded.Category] {
		problems = append(problems, fmt.Errorf("category %q desconhecida", decoded.Category))
	}
	if !knownConnectionTypes[decoded.ConnectionType] {
		problems = append(problems, fmt.Errorf("connectionType %q desconhecido", decoded.ConnectionType))
	}
	if decoded.Contract != "" && decoded.Contract != operationContract {
		problems = append(problems, fmt.Errorf("contract %q desconhecido", decoded.Contract))
	}
	if decoded.Profile == "" {
		problems = append(problems, errors.New("profile vazio"))
	}
	if decoded.TimeoutSeconds < 1 {
		problems = append(problems, fmt.Errorf("timeoutSeconds %d menor que 1", decoded.TimeoutSeconds))
	}
	if decoded.HeartbeatSeconds < 1 || decoded.HeartbeatSeconds >= decoded.TimeoutSeconds {
		problems = append(problems, fmt.Errorf("heartbeatSeconds %d fora de 1 a timeoutSeconds - 1", decoded.HeartbeatSeconds))
	}
	if len(decoded.Input) == 0 {
		problems = append(problems, errors.New("input ausente"))
	}
	return errors.Join(problems...)
}
