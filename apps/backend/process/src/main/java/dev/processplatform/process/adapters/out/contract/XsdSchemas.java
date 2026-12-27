package dev.processplatform.process.adapters.out.contract;

import java.util.Optional;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;

import org.apache.ws.commons.schema.XmlSchema;
import org.apache.ws.commons.schema.XmlSchemaCollection;
import org.apache.ws.commons.schema.XmlSchemaElement;
import org.apache.ws.commons.schema.XmlSchemaGroup;
import org.apache.ws.commons.schema.XmlSchemaGroupParticle;
import org.apache.ws.commons.schema.XmlSchemaType;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** Os esquemas que um WSDL traz dentro dele, para achar pelo nome. */
final class XsdSchemas {

  static final String NAMESPACE = XMLConstants.W3C_XML_SCHEMA_NS_URI;

  private final XmlSchemaCollection collection = new XmlSchemaCollection();

  /**
   * WHY: o resolvedor padrão da biblioteca abre o endereço de cada
   * {@code import}. Este nunca devolve nada: o que está em outro arquivo fica
   * sem tipo, e só a operação que depende dele é recusada.
   */
  private XsdSchemas() {
    collection.setSchemaResolver((namespace, location, base) -> null);
  }

  /**
   * NOTE: dois esquemas do mesmo arquivo podem ter o mesmo espaço de nomes; o
   * número no nome de cada um os mantém separados.
   */
  static XsdSchemas of(Document document) {
    XsdSchemas schemas = new XsdSchemas();
    NodeList found = document.getElementsByTagNameNS(NAMESPACE, "schema");
    for (int index = 0; index < found.getLength(); index++) {
      schemas.collection.read((Element) found.item(index), "types-" + index);
    }
    return schemas;
  }

  Optional<XmlSchemaElement> element(QName name) {
    return Optional.ofNullable(collection.getElementByQName(name));
  }

  Optional<XmlSchemaType> type(QName name) {
    return Optional.ofNullable(name).map(collection::getTypeByQName);
  }

  Optional<XmlSchemaGroupParticle> group(QName name) {
    for (XmlSchema schema : collection.getXmlSchemas()) {
      XmlSchemaGroup group = schema.getGroupByName(name);
      if (group != null) {
        return Optional.of(group.getParticle());
      }
    }
    return Optional.empty();
  }
}
