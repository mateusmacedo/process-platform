package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;

import org.apache.ws.commons.schema.XmlSchemaAttribute;
import org.apache.ws.commons.schema.XmlSchemaAttributeGroup;
import org.apache.ws.commons.schema.XmlSchemaAttributeGroupRef;
import org.apache.ws.commons.schema.XmlSchemaAttributeOrGroupRef;
import org.apache.ws.commons.schema.XmlSchemaUse;

/** Os nomes dos atributos de um tipo, que a chamada não leva. */
record XsdAttributes(List<String> all, List<String> required) {

  static XsdAttributes of(List<XmlSchemaAttributeOrGroupRef> declared) {
    XsdAttributes found = new XsdAttributes(new ArrayList<>(),
        new ArrayList<>());
    declared.forEach(found::add);
    return found;
  }

  /** NOTE: o grupo de atributos aparece pelo nome dele, e não aberto. */
  private void add(XmlSchemaAttributeOrGroupRef declared) {
    switch (declared) {
      case XmlSchemaAttribute attribute -> add(attribute);
      case XmlSchemaAttributeGroupRef reference -> add(reference);
      default -> throw new OperationRefused(
          "O arquivo usa uma forma de atributo que não é lida.");
    }
  }

  private void add(XmlSchemaAttribute attribute) {
    String name = attribute.getWireName().getLocalPart();
    if (attribute.getUse() == XmlSchemaUse.PROHIBITED) {
      return;
    }
    all.add(name);
    if (attribute.getUse() == XmlSchemaUse.REQUIRED) {
      required.add(name);
    }
  }

  private void add(XmlSchemaAttributeGroupRef reference) {
    String name = reference.getRef().getTargetQName().getLocalPart();
    XmlSchemaAttributeGroup group = reference.getRef().getTarget();
    all.add(name);
    if (group != null && requiresOne(group)) {
      required.add(name);
    }
  }

  private static boolean requiresOne(XmlSchemaAttributeGroup group) {
    return group.getAttributes().stream()
        .anyMatch(member -> member instanceof XmlSchemaAttribute attribute
            && attribute.getUse() == XmlSchemaUse.REQUIRED);
  }
}
