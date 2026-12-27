package dev.processplatform.process.adapters.out.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.wsdl.Binding;
import javax.wsdl.BindingFault;
import javax.wsdl.BindingInput;
import javax.wsdl.BindingOperation;
import javax.wsdl.BindingOutput;
import javax.wsdl.Port;
import javax.wsdl.WSDLException;
import javax.wsdl.extensions.ExtensionRegistry;
import javax.wsdl.extensions.mime.MIMEMultipartRelated;
import javax.wsdl.extensions.mime.MIMEPart;
import javax.wsdl.extensions.soap.SOAPHeader;
import javax.wsdl.extensions.soap12.SOAP12Header;
import javax.wsdl.factory.WSDLFactory;
import javax.xml.namespace.QName;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.domain.model.ContractFile;
import io.quarkus.runtime.annotations.RegisterForReflection;

class WsdlLibraryTypesTest {

  private static final String FACTORY = "javax.wsdl.factory.WSDLFactory";
  private static final String SOAP = "http://schemas.xmlsoap.org/wsdl/soap/";
  private static final String SOAP_12 = "http://schemas.xmlsoap.org/wsdl/soap12/";
  private static final String MIME = "http://schemas.xmlsoap.org/wsdl/mime/";
  private static final List<Class<?>> PLACES = List.of(Binding.class,
      BindingOperation.class, BindingInput.class, BindingOutput.class,
      BindingFault.class, Port.class, MIMEPart.class);

  /** NOTE: o que vai dentro destes três a biblioteca não lista. */
  private static final Map<Class<?>, QName> INSIDE_OTHERS = Map.of(
      SOAPHeader.class, new QName(SOAP, "headerfault"), SOAP12Header.class,
      new QName(SOAP_12, "headerfault"), MIMEMultipartRelated.class,
      new QName(MIME, "part"));

  /** WHY: a versão nova da biblioteca pode criar uma classe a mais. */
  @Test
  void declaresEveryClassThatTheLibraryCreates() throws WSDLException {
    Set<Class<?>> declared = Set.of(WsdlLibraryTypes.class
        .getAnnotation(RegisterForReflection.class).targets());
    WSDLFactory factory = WSDLFactory.newInstance();
    ExtensionRegistry registry = factory.newPopulatedExtensionRegistry();
    Set<Class<?>> created = new HashSet<>(Set.of(factory.getClass()));
    for (Class<?> place : PLACES) {
      for (Object element : registry.getAllowableExtensions(place)) {
        created.add(
            registry.createExtension(place, (QName) element).getClass());
      }
    }
    for (Map.Entry<Class<?>, QName> inside : INSIDE_OTHERS.entrySet()) {
      created.add(registry.createExtension(inside.getKey(), inside.getValue())
          .getClass());
    }

    assertEquals(created, declared);
  }

  @Test
  void blamesTheServiceAndNotTheFileForAMissingClass() {
    ContractFile file = Wsdls.sampleStock();
    String before = System.getProperty(FACTORY);
    System.setProperty(FACTORY, "nao.existe.Fabrica");
    try {
      assertThrows(IllegalStateException.class, () -> Proposals.list(file));
    } finally {
      if (before == null) {
        System.clearProperty(FACTORY);
      } else {
        System.setProperty(FACTORY, before);
      }
    }
  }
}
