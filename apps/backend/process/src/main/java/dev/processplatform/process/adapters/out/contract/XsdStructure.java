package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.ArrayList;
import java.util.List;

import javax.xml.namespace.QName;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.process.graph.domain.model.SoapBinding;
import org.apache.ws.commons.schema.XmlSchemaAll;
import org.apache.ws.commons.schema.XmlSchemaAny;
import org.apache.ws.commons.schema.XmlSchemaChoice;
import org.apache.ws.commons.schema.XmlSchemaComplexType;
import org.apache.ws.commons.schema.XmlSchemaElement;
import org.apache.ws.commons.schema.XmlSchemaGroupRef;
import org.apache.ws.commons.schema.XmlSchemaParticle;
import org.apache.ws.commons.schema.XmlSchemaSequence;
import org.apache.ws.commons.schema.XmlSchemaSimpleType;
import org.apache.ws.commons.schema.XmlSchemaType;

/**
 * Lê a estrutura de um elemento do envelope: o esquema dos campos, para o
 * conversor, e o elemento XML de cada campo, na ordem da sequência.
 *
 * <p>
 * NOTE: o que não cabe num campo opcional fica de fora, com um aviso. No
 * pedido, o obrigatório que não cabe recusa a operação, porque a chamada nunca
 * daria certo.
 */
final class XsdStructure {

  /** O sentido da mensagem: o pedido que a chamada envia ou a resposta. */
  enum Direction {
    REQUEST,
    RESPONSE
  }

  /**
   * O que saiu da leitura. {@code schema} é o de um objeto ou, no elemento que
   * guarda só um valor, o do valor.
   */
  record Read(ObjectNode schema, List<SoapBinding.Part> parts) {

    boolean hasFields() {
      return !schema.path(SchemaParts.PROPERTIES).isEmpty();
    }

    boolean isValue() {
      return !schema.has(SchemaParts.PROPERTIES);
    }
  }

  /** Como um grupo muda os elementos dele. */
  private record Occurrence(boolean optional, boolean repeated) {

    static final Occurrence ONCE = new Occurrence(false, false);

    Occurrence inside(boolean alsoOptional, boolean alsoRepeated) {
      return new Occurrence(optional || alsoOptional,
          repeated || alsoRepeated);
    }
  }

  private final XsdSchemas schemas;
  private final OperationNotices notices;
  private final boolean sent;
  private final List<SoapBinding.Part> parts = new ArrayList<>();
  private final XsdTrail trail = new XsdTrail();

  private XsdStructure(XsdSchemas schemas, Direction direction,
      OperationNotices notices) {
    this.schemas = schemas;
    this.sent = direction == Direction.REQUEST;
    this.notices = notices;
  }

  static Read read(QName element, XsdSchemas schemas, Direction direction,
      OperationNotices notices) {
    XmlSchemaElement declared = schemas.element(element)
        .orElseThrow(() -> elsewhere("O elemento", element));
    XsdStructure structure = new XsdStructure(schemas, direction, notices);
    ObjectNode schema = structure.schemaOf(declared, "");
    return new Read(schema, List.copyOf(structure.parts));
  }

  static OperationRefused elsewhere(String what, QName name) {
    return new OperationRefused(what + " " + quoted(name.getLocalPart())
        + " não está descrito no arquivo, e outro arquivo não é buscado.");
  }

  static SoapBinding.ElementName nameOf(QName name) {
    String namespace = name.getNamespaceURI();
    return new SoapBinding.ElementName(name.getLocalPart(),
        namespace.isEmpty() ? null : namespace);
  }

  private ObjectNode schemaOf(XmlSchemaElement element, String path) {
    trail.count();
    XmlSchemaType type = element.getSchemaType();
    if (type == null) {
      throw element.getSchemaTypeName() == null
          ? new OperationRefused("O arquivo não diz o tipo do elemento "
              + quoted(element.getName()) + ".")
          : elsewhere("O tipo", element.getSchemaTypeName());
    }
    if (element.isAbstractElement()) {
      throw abstractOne(element.getName());
    }
    return schemaOf(type, path);
  }

  private static OperationRefused abstractOne(String name) {
    return new OperationRefused("O serviço espera uma das variações de "
        + quoted(name) + ", e a chamada não diz qual.");
  }

  private ObjectNode schemaOf(XmlSchemaType type, String path) {
    if (!(type instanceof XmlSchemaComplexType complex)) {
      return XsdValues.schemaOf((XmlSchemaSimpleType) type, schemas);
    }
    if (complex.isAbstract()) {
      throw abstractOne(complex.getName());
    }
    trail.enter(complex);
    try {
      return contentOf(complex, path);
    } finally {
      trail.leave(complex);
    }
  }

  private ObjectNode contentOf(XmlSchemaComplexType type, String path) {
    XsdContent content = XsdContent.of(type);
    if (content.text() != null) {
      checkAttributes(content, path);
      return schemaOf(typeNamed(content.text()), path);
    }
    XsdLevel level = new XsdLevel(path);
    addFields(level, content);
    return level.schema();
  }

  private XmlSchemaType typeNamed(QName name) {
    return schemas.type(name).orElseThrow(() -> elsewhere("O tipo", name));
  }

  private void addFields(XsdLevel level, XsdContent content) {
    checkAttributes(content, level.path());
    if (content.base() != null) {
      addBase(level, content.base());
    }
    addParticle(level, content.particle(), Occurrence.ONCE);
  }

  /** NOTE: os elementos da base vêm antes dos que a extensão acrescenta. */
  private void addBase(XsdLevel level, QName name) {
    if (typeNamed(name) instanceof XmlSchemaComplexType base) {
      trail.enter(base);
      try {
        addFields(level, XsdContent.of(base));
      } finally {
        trail.leave(base);
      }
    }
  }

  private void checkAttributes(XsdContent content, String path) {
    XsdAttributes attributes = XsdAttributes.of(content.attributes());
    if (sent && !attributes.required().isEmpty()) {
      throw new OperationRefused("O serviço exige os atributos "
          + quoted(attributes.required()) + ", e a chamada só leva elementos.");
    }
    if (!attributes.all().isEmpty()) {
      drop(path, "attribute-dropped", "Os atributos "
          + quoted(attributes.all()) + " ficaram de fora: a chamada só leva"
          + " elementos.");
    }
  }

  private void drop(String path, String code, String message) {
    if (path.isEmpty()) {
      notices.add(code, message);
    } else {
      notices.addTo(path, code, message);
    }
  }

  private void addParticle(XsdLevel level, XmlSchemaParticle particle,
      Occurrence outside) {
    if (particle == null || particle.getMaxOccurs() == 0) {
      return;
    }
    trail.count();
    boolean optional = particle.getMinOccurs() == 0;
    boolean repeated = particle.getMaxOccurs() > 1;
    switch (particle) {
      case XmlSchemaElement element -> addElement(level, element,
          outside.inside(optional, repeated));
      case XmlSchemaSequence sequence -> addGroup(level, sequence.getItems(),
          outside.inside(optional, repeatsInOrder(level, repeated)));
      case XmlSchemaAll all -> addGroup(level, all.getItems(),
          outside.inside(optional, repeated));
      case XmlSchemaChoice choice -> addChoice(level, choice,
          outside.inside(true, repeated));
      case XmlSchemaGroupRef group -> addReference(level, group,
          outside.inside(optional, repeatsInOrder(level, repeated)));
      case XmlSchemaAny any -> addAnything(level,
          outside.inside(optional, repeated));
      default -> throw new OperationRefused(
          "O arquivo usa uma forma de estrutura que não é lida.");
    }
  }

  private void addGroup(XsdLevel level, List<?> items, Occurrence inside) {
    for (Object item : items) {
      addParticle(level, (XmlSchemaParticle) item, inside);
    }
  }

  /**
   * WHY: numa sequência que se repete, os elementos se alternam. A chamada
   * escreve todos os de um nome antes dos do seguinte, então o pedido leva uma
   * volta só; na resposta, cada nome traz a lista dele.
   */
  private boolean repeatsInOrder(XsdLevel level, boolean repeated) {
    if (repeated) {
      drop(level.path(), "group-repetition-dropped", sent
          ? "O grupo de elementos que se repete vai uma vez só."
          : "O grupo de elementos que se repete vira uma lista por elemento.");
    }
    return repeated && !sent;
  }

  private void addChoice(XsdLevel level, XmlSchemaChoice choice,
      Occurrence inside) {
    drop(level.path(), "choice-optional", "O serviço aceita um elemento entre"
        + " vários; cada um entrou como campo opcional, e só um deve ser"
        + " preenchido.");
    addGroup(level, choice.getItems(), inside);
  }

  private void addReference(XsdLevel level, XmlSchemaGroupRef reference,
      Occurrence inside) {
    QName name = reference.getRefName();
    XmlSchemaParticle group = schemas.group(name)
        .orElseThrow(() -> elsewhere("O grupo", name));
    trail.enter(group);
    try {
      addParticle(level, group, inside);
    } finally {
      trail.leave(group);
    }
  }

  private void addAnything(XsdLevel level, Occurrence inside) {
    if (sent && !inside.optional()) {
      throw new OperationRefused("O serviço exige um conteúdo livre (any), que"
          + " o arquivo não descreve.");
    }
    drop(level.path(), "any-dropped",
        "O conteúdo livre (any) ficou de fora: o arquivo não o descreve.");
  }

  private void addElement(XsdLevel level, XmlSchemaElement element,
      Occurrence occurrence) {
    QName name = element.getWireName();
    boolean needed = !occurrence.optional();
    String field = level.nameFor(name);
    String path = level.pathOf(field);
    if (!level.accepts(name)) {
      leaveOut(path, needed, new OperationRefused("O elemento "
          + quoted(name.getLocalPart())
          + " aparece mais de uma vez no mesmo lugar; só o primeiro entrou."));
      return;
    }
    parts.add(new SoapBinding.Part(path, nameOf(name)));
    try {
      XmlSchemaElement declared = declared(element);
      JsonNode schema = schemaOf(declared, path);
      level.add(field, occurrence.repeated() ? listOf(schema) : schema,
          needed && (sent || !declared.isNillable()));
      addNotices(field, path, name);
    } catch (OperationRefused reason) {
      leaveOut(path, needed, reason);
    }
  }

  private XmlSchemaElement declared(XmlSchemaElement element) {
    if (!element.isRef()) {
      return element;
    }
    XmlSchemaElement target = element.getRef().getTarget();
    if (target == null) {
      throw elsewhere("O elemento", element.getRef().getTargetQName());
    }
    return target;
  }

  private void leaveOut(String path, boolean needed, OperationRefused reason) {
    if (sent && needed || trail.isTooLarge()) {
      throw reason;
    }
    notices.addTo(path, "element-dropped", reason.getMessage());
  }

  private void addNotices(String field, String path, QName name) {
    if (!field.equals(name.getLocalPart())) {
      notices.addTo(path, "field-renamed",
          "O elemento " + quoted(name.getLocalPart()) + " do arquivo se chama "
              + quoted(field) + " no processo.");
    }
  }

  private static ObjectNode listOf(JsonNode item) {
    ObjectNode list = JsonNodeFactory.instance.objectNode();
    list.put("type", "array");
    list.set("items", item);
    return list;
  }
}
