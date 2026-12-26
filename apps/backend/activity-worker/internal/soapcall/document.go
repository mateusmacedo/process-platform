package soapcall

import (
	"bytes"
	"encoding/xml"
	"errors"
	"fmt"
	"io"
	"mime"
	"strings"
)

const (
	maxDepth       = 32
	schemaInstance = "http://www.w3.org/2001/XMLSchema-instance"
	charsetUTF8    = "utf-8"
	charsetLatin1  = "iso-8859-1"
	utf8ByteOrder  = "\uFEFF"
)

// node é um elemento lido da resposta. Os métodos dele aceitam o nó ausente,
// que não tem nada dentro.
type node struct {
	name     xml.Name
	isNil    bool
	text     []byte
	children []*node
}

func (n *node) named(name xml.Name) []*node {
	if n == nil {
		return nil
	}
	var found []*node
	for _, child := range n.children {
		if child.name == name {
			found = append(found, child)
		}
	}
	return found
}

func (n *node) child(name xml.Name) *node {
	if found := n.named(name); len(found) > 0 {
		return found[0]
	}
	return nil
}

// childOfAnySpace acha o elemento só pelo nome, sem ligar para maiúsculas.
//
// WHY: os membros do Fault não têm espaço de nomes no SOAP 1.1 e têm no 1.2, e
// há serviço que os escreve no do envelope também no 1.1.
func (n *node) childOfAnySpace(local string) *node {
	if n == nil {
		return nil
	}
	for _, child := range n.children {
		if strings.EqualFold(child.name.Local, local) {
			return child
		}
	}
	return nil
}

// soapBody devolve o corpo do envelope, de qualquer uma das duas versões; nil é
// a resposta que não é um envelope SOAP que se possa ler.
func soapBody(content []byte, contentType string) *node {
	root := parseDocument(content, contentType)
	if root == nil || root.name.Local != "Envelope" {
		return nil
	}
	for _, namespace := range envelopeNamespaces {
		if root.name.Space == namespace {
			return root.child(xml.Name{Space: namespace, Local: "Body"})
		}
	}
	return nil
}

// parseDocument devolve o elemento da raiz, ou nil quando o texto não é um
// documento XML aceito.
func parseDocument(content []byte, contentType string) *node {
	decoder := decoderOf(content, contentType)
	if decoder == nil {
		return nil
	}
	document := &node{}
	tree := treeBuilder{open: []*node{document}}
	for {
		token, err := decoder.Token()
		if errors.Is(err, io.EOF) {
			return document.root()
		}
		if err != nil || !tree.add(token) {
			return nil
		}
	}
}

// root é o único elemento do documento, sem texto solto em volta.
func (n *node) root() *node {
	if len(n.children) != 1 || len(bytes.TrimSpace(n.text)) > 0 {
		return nil
	}
	return n.children[0]
}

// treeBuilder monta a árvore; open são os elementos ainda abertos, do documento
// ao mais fundo.
type treeBuilder struct {
	open []*node
}

// add é false no que a resposta não pode trazer: DOCTYPE e aninhamento fundo.
func (t *treeBuilder) add(token xml.Token) bool {
	current := t.open[len(t.open)-1]
	switch typed := token.(type) {
	case xml.Directive:
		return false
	case xml.StartElement:
		if len(t.open) > maxDepth {
			return false
		}
		child := &node{name: typed.Name, isNil: declaredNil(typed.Attr)}
		current.children = append(current.children, child)
		t.open = append(t.open, child)
	case xml.EndElement:
		t.open = t.open[:len(t.open)-1]
	case xml.CharData:
		current.text = append(current.text, typed...)
	}
	return true
}

// declaredNil diz se o elemento traz xsi:nil, o vazio que conta como ausente.
func declaredNil(attributes []xml.Attr) bool {
	for _, attribute := range attributes {
		if attribute.Name.Space == schemaInstance && attribute.Name.Local == "nil" {
			return attribute.Value == "true" || attribute.Value == "1"
		}
	}
	return false
}

// decoderOf lê o texto na codificação do cabeçalho HTTP, que vence a do
// documento (RFC 7303), ou na do documento quando o cabeçalho não a diz. nil é
// a codificação que o conector não lê.
func decoderOf(content []byte, contentType string) *xml.Decoder {
	charset := charsetOf(contentType)
	switch charset {
	case charsetLatin1:
		content = fromLatin1(content)
	case charsetUTF8, "":
		content = bytes.TrimPrefix(content, []byte(utf8ByteOrder))
	default:
		return nil
	}
	decoder := xml.NewDecoder(bytes.NewReader(content))
	decoder.CharsetReader = declaredCharset
	if charset != "" {
		decoder.CharsetReader = alreadyDecoded
	}
	return decoder
}

// charsetOf devolve vazio quando o cabeçalho não diz a codificação.
func charsetOf(contentType string) string {
	_, parameters, err := mime.ParseMediaType(contentType)
	if err != nil {
		return ""
	}
	return strings.ToLower(parameters["charset"])
}

// declaredCharset converte o documento que se declara em ISO-8859-1.
func declaredCharset(label string, input io.Reader) (io.Reader, error) {
	if !strings.EqualFold(label, charsetLatin1) {
		return nil, fmt.Errorf("codificação %q não aceita", label)
	}
	content, err := io.ReadAll(input)
	if err != nil {
		return nil, err
	}
	return bytes.NewReader(fromLatin1(content)), nil
}

func alreadyDecoded(_ string, input io.Reader) (io.Reader, error) {
	return input, nil
}

// fromLatin1 passa o texto de ISO-8859-1 para UTF-8: cada byte é o caractere do
// mesmo número.
func fromLatin1(content []byte) []byte {
	decoded := make([]byte, 0, len(content))
	for _, char := range content {
		decoded = append(decoded, string(rune(char))...)
	}
	return decoded
}
