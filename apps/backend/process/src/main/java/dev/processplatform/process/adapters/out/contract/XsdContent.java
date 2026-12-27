package dev.processplatform.process.adapters.out.contract;

import java.util.List;

import javax.xml.namespace.QName;

import org.apache.ws.commons.schema.XmlSchemaAttributeOrGroupRef;
import org.apache.ws.commons.schema.XmlSchemaComplexContentExtension;
import org.apache.ws.commons.schema.XmlSchemaComplexContentRestriction;
import org.apache.ws.commons.schema.XmlSchemaComplexType;
import org.apache.ws.commons.schema.XmlSchemaContentModel;
import org.apache.ws.commons.schema.XmlSchemaParticle;
import org.apache.ws.commons.schema.XmlSchemaSimpleContentExtension;
import org.apache.ws.commons.schema.XmlSchemaSimpleContentRestriction;

/**
 * O que um tipo complexo tem dentro, igual nas cinco formas de o escrever.
 * {@code text} é o tipo do texto no elemento que só tem texto e atributos;
 * {@code base} é o tipo cujos elementos vêm antes dos de {@code particle}. Os
 * três podem faltar ({@code null}).
 */
record XsdContent(QName text, QName base, XmlSchemaParticle particle,
    List<XmlSchemaAttributeOrGroupRef> attributes) {

  /**
   * NOTE: a restrição escreve de novo tudo o que mantém da base; por isso a
   * base dela não é lida.
   */
  static XsdContent of(XmlSchemaComplexType type) {
    XmlSchemaContentModel model = type.getContentModel();
    return switch (model == null ? null : model.getContent()) {
      case XmlSchemaSimpleContentExtension content ->
        new XsdContent(content.getBaseTypeName(), null, null,
            content.getAttributes());
      case XmlSchemaSimpleContentRestriction content ->
        new XsdContent(content.getBaseTypeName(), null, null,
            content.getAttributes());
      case XmlSchemaComplexContentExtension content ->
        new XsdContent(null, content.getBaseTypeName(), content.getParticle(),
            content.getAttributes());
      case XmlSchemaComplexContentRestriction content -> new XsdContent(null,
          null, content.getParticle(), content.getAttributes());
      case null, default ->
        new XsdContent(null, null, type.getParticle(), type.getAttributes());
    };
  }
}
