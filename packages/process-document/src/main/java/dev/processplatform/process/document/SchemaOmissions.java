package dev.processplatform.process.document;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.SchemaOmission;
import dev.processplatform.process.graph.domain.model.StructureLimits;

/** O que não coube do esquema trazido, com o motivo de cada ponto. */
final class SchemaOmissions {

  private static final int MAX_ECHO = 80;
  private static final int MAX_PATH = 160;
  private static final String LEFT_OUT = " e ficou de fora.";

  private final List<SchemaOmission> found = new ArrayList<>();

  List<SchemaOmission> found() {
    return List.copyOf(found);
  }

  void externalReference(SchemaPlace at, String address) {
    add("external-reference", at, reference(at, address) + ", que está fora"
        + " do arquivo. Nada é buscado em outro endereço, e essa parte ficou"
        + " de fora.");
  }

  void unresolvedReference(SchemaPlace at, String address) {
    add("unresolved-reference", at, reference(at, address) + ", que não"
        + " existe no arquivo, e essa parte ficou de fora.");
  }

  void circularReference(SchemaPlace at, String address) {
    add("circular-reference", at, reference(at, address) + ", que volta a si"
        + " mesma, e a repetição ficou de fora.");
  }

  void depthLimit(SchemaPlace at) {
    add("depth-limit", at, subject(at) + " passa de "
        + StructureLimits.MAX_DEPTH + " níveis de campos" + LEFT_OUT);
  }

  void fieldLimit(SchemaPlace at) {
    add("field-limit", at, subject(at) + " ficou de fora: um objeto tem até "
        + StructureLimits.MAX_FIELDS + " campos, e a estrutura inteira, até "
        + StructureLimits.MAX_TOTAL_FIELDS + ".");
  }

  void nameNotAccepted(SchemaPlace at, boolean required) {
    String needed = required
        ? "Ela era obrigatória."
        : "Ela não era obrigatória.";
    add("name-not-accepted", at, "A propriedade " + quoted(at.path())
        + " ficou de fora: o nome de um campo tem até "
        + StructureLimits.MAX_NAME + " letras sem acento, números ou \"_\". "
        + needed);
  }

  void typeMissing(SchemaPlace at) {
    add("type-missing", at, subject(at) + " não declara um tipo" + LEFT_OUT);
  }

  void typeNotSupported(SchemaPlace at, List<String> types) {
    add("type-not-supported", at, subject(at) + " tem o tipo "
        + quoted(String.join(" ou ", types)) + ", que não cabe na estrutura,"
        + LEFT_OUT);
  }

  void keywordNotSupported(SchemaPlace at, String keyword, boolean kept) {
    add("keyword-not-supported", at, subject(at) + " usa " + quoted(keyword)
        + ", que não cabe na estrutura,"
        + (kept ? " e entrou sem essa parte." : LEFT_OUT));
  }

  void listItemNotSupported(SchemaPlace at) {
    add("list-item-not-supported", at, subject(at) + " é uma lista cujos itens"
        + " não cabem na estrutura" + LEFT_OUT
        + " Entram listas de valores simples ou de objetos.");
  }

  void listInList(SchemaPlace at) {
    add("list-in-list", at, subject(at) + " é uma lista dentro de outra, que"
        + " não cabe na estrutura," + LEFT_OUT);
  }

  void objectWithoutFields(SchemaPlace at) {
    add("object-without-fields", at, at.path().isEmpty()
        ? "O esquema não tem nenhum campo que coubesse na estrutura."
        : subject(at) + " é um objeto sem nenhum campo que coubesse"
            + LEFT_OUT);
  }

  void optionsNotAccepted(SchemaPlace at) {
    add("options-not-accepted", at, subject(at) + " entrou sem a lista de"
        + " valores: ela aceita até " + StructureLimits.MAX_OPTIONS
        + " textos de até " + StructureLimits.MAX_OPTION + " caracteres.");
  }

  void titleTooLong(SchemaPlace at) {
    add("title-too-long", at, subject(at) + " entrou sem o título, que tem"
        + " mais de " + StructureLimits.MAX_TITLE + " caracteres; vale o"
        + " nome.");
  }

  void formatAsText(SchemaPlace at, String format) {
    add("format-as-text", at, subject(at) + " tem o formato " + quoted(format)
        + ", que não cabe na estrutura, e entrou como texto.");
  }

  void conflictingField(SchemaPlace at) {
    add("conflicting-field", at, subject(at) + " aparece mais de uma vez com"
        + " formas diferentes; ficou a primeira.");
  }

  void requiredWithoutField(SchemaPlace at) {
    add("required-without-field", at, "O arquivo exige " + quoted(at.path())
        + ", mas não declara essa propriedade.");
  }

  void descriptionDropped(SchemaPlace at) {
    add("description-dropped", at, subject(at) + " entrou sem a descrição,"
        + " que a estrutura não guarda.");
  }

  void keywordsDropped(SchemaPlace at, List<String> keywords) {
    add("keywords-dropped", at, subject(at) + " entrou sem "
        + quoted(String.join(", ", keywords)) + ", que a estrutura não"
        + " guarda.");
  }

  private void add(String code, SchemaPlace at, String message) {
    found.add(new SchemaOmission(code, shortened(at.path(), MAX_PATH),
        message));
  }

  private static String subject(SchemaPlace at) {
    return at.path().isEmpty() ? "O esquema" : "O campo " + quoted(at.path());
  }

  private static String reference(SchemaPlace at, String address) {
    return subject(at) + " refere " + quoted(address);
  }

  static String quoted(String text) {
    return "\"" + shortened(text, MAX_ECHO) + "\"";
  }

  private static String shortened(String text, int limit) {
    return text.length() <= limit ? text : text.substring(0, limit) + "...";
  }
}
