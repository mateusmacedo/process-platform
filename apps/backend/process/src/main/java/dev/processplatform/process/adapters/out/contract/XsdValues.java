package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.Set;

import javax.xml.namespace.QName;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;

import org.apache.ws.commons.schema.XmlSchemaEnumerationFacet;
import org.apache.ws.commons.schema.XmlSchemaFacet;
import org.apache.ws.commons.schema.XmlSchemaLengthFacet;
import org.apache.ws.commons.schema.XmlSchemaMaxExclusiveFacet;
import org.apache.ws.commons.schema.XmlSchemaMaxInclusiveFacet;
import org.apache.ws.commons.schema.XmlSchemaMaxLengthFacet;
import org.apache.ws.commons.schema.XmlSchemaMinExclusiveFacet;
import org.apache.ws.commons.schema.XmlSchemaMinInclusiveFacet;
import org.apache.ws.commons.schema.XmlSchemaMinLengthFacet;
import org.apache.ws.commons.schema.XmlSchemaPatternFacet;
import org.apache.ws.commons.schema.XmlSchemaSimpleType;
import org.apache.ws.commons.schema.XmlSchemaSimpleTypeRestriction;
import org.apache.ws.commons.schema.XmlSchemaType;

/** Traduz um tipo simples do XML Schema em JSON Schema. */
final class XsdValues {

  private static final String TYPE = "type";
  private static final String FORMAT = "format";
  private static final String ENUM = "enum";
  private static final int MAX_BASES = 100;
  private static final Set<String> NUMBERS = Set.of("decimal", "integer",
      "long", "int", "short", "byte", "nonNegativeInteger", "positiveInteger",
      "nonPositiveInteger", "negativeInteger", "unsignedLong", "unsignedInt",
      "unsignedShort", "unsignedByte", "float", "double");
  private static final Set<String> ANYTHING = Set.of("anyType",
      "anySimpleType", "anyAtomicType");

  private final XsdSchemas schemas;
  private final ObjectNode schema = JsonNodeFactory.instance.objectNode();

  private XsdValues(XsdSchemas schemas) {
    this.schemas = schemas;
  }

  static ObjectNode schemaOf(XmlSchemaSimpleType type, XsdSchemas schemas) {
    XsdValues values = new XsdValues(schemas);
    values.read(type);
    return values.schema;
  }

  /** NOTE: a união e a lista do XML Schema viajam como um texto só. */
  private void read(XmlSchemaSimpleType declared) {
    XmlSchemaType type = declared;
    for (int bases = 0; bases < MAX_BASES; bases++) {
      if (isBuiltIn(type)) {
        addBuiltIn(type.getQName().getLocalPart());
        return;
      }
      if (!(type instanceof XmlSchemaSimpleType simple && simple
          .getContent() instanceof XmlSchemaSimpleTypeRestriction restriction)) {
        schema.put(TYPE, "string");
        return;
      }
      addFacets(restriction.getFacets());
      type = baseOf(restriction);
    }
    throw new OperationRefused("Um tipo do arquivo é definido por ele mesmo.");
  }

  private static boolean isBuiltIn(XmlSchemaType type) {
    QName name = type.getQName();
    return name != null && XsdSchemas.NAMESPACE.equals(name.getNamespaceURI());
  }

  private XmlSchemaType baseOf(XmlSchemaSimpleTypeRestriction restriction) {
    if (restriction.getBaseType() != null) {
      return restriction.getBaseType();
    }
    return schemas.type(restriction.getBaseTypeName())
        .orElseThrow(() -> XsdStructure.elsewhere("O tipo",
            restriction.getBaseTypeName()));
  }

  private void addBuiltIn(String name) {
    if (ANYTHING.contains(name)) {
      throw new OperationRefused(
          "O arquivo não diz o que o elemento guarda (" + name + ").");
    }
    schema.put(TYPE, NUMBERS.contains(name) ? "number" : "string");
    switch (name) {
      case "boolean" -> schema.put(TYPE, name);
      case "date", "time" -> schema.put(FORMAT, name);
      case "dateTime" -> schema.put(FORMAT, "date-time");
      default -> schema.without(FORMAT);
    }
  }

  /**
   * NOTE: as opções que valem são as do tipo mais de fora, que é lido
   * primeiro. As outras regras só passam para o conversor dizer que saíram.
   */
  private void addFacets(List<XmlSchemaFacet> facets) {
    boolean first = !schema.has(ENUM);
    for (XmlSchemaFacet facet : facets) {
      if (facet instanceof XmlSchemaEnumerationFacet option) {
        addOption(option, first);
      } else {
        addRule(facet);
      }
    }
  }

  private void addOption(XmlSchemaEnumerationFacet option, boolean first) {
    if (first) {
      ArrayNode options = schema.withArray(ENUM);
      options.add(String.valueOf(option.getValue()));
    }
  }

  private void addRule(XmlSchemaFacet facet) {
    String keyword = switch (facet) {
      case XmlSchemaPatternFacet pattern -> "pattern";
      case XmlSchemaLengthFacet length -> "maxLength";
      case XmlSchemaMaxLengthFacet length -> "maxLength";
      case XmlSchemaMinLengthFacet length -> "minLength";
      case XmlSchemaMinInclusiveFacet limit -> "minimum";
      case XmlSchemaMaxInclusiveFacet limit -> "maximum";
      case XmlSchemaMinExclusiveFacet limit -> "exclusiveMinimum";
      case XmlSchemaMaxExclusiveFacet limit -> "exclusiveMaximum";
      default -> null;
    };
    if (keyword != null) {
      schema.put(keyword, String.valueOf(facet.getValue()));
    }
  }
}
