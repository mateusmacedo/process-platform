package dev.processplatform.process.adapters.out.contract;

import com.ibm.wsdl.extensions.http.HTTPAddressImpl;
import com.ibm.wsdl.extensions.http.HTTPBindingImpl;
import com.ibm.wsdl.extensions.http.HTTPOperationImpl;
import com.ibm.wsdl.extensions.http.HTTPUrlEncodedImpl;
import com.ibm.wsdl.extensions.http.HTTPUrlReplacementImpl;
import com.ibm.wsdl.extensions.mime.MIMEContentImpl;
import com.ibm.wsdl.extensions.mime.MIMEMimeXmlImpl;
import com.ibm.wsdl.extensions.mime.MIMEMultipartRelatedImpl;
import com.ibm.wsdl.extensions.mime.MIMEPartImpl;
import com.ibm.wsdl.extensions.soap.SOAPAddressImpl;
import com.ibm.wsdl.extensions.soap.SOAPBindingImpl;
import com.ibm.wsdl.extensions.soap.SOAPBodyImpl;
import com.ibm.wsdl.extensions.soap.SOAPFaultImpl;
import com.ibm.wsdl.extensions.soap.SOAPHeaderFaultImpl;
import com.ibm.wsdl.extensions.soap.SOAPHeaderImpl;
import com.ibm.wsdl.extensions.soap.SOAPOperationImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12AddressImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12BindingImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12BodyImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12FaultImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12HeaderFaultImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12HeaderImpl;
import com.ibm.wsdl.extensions.soap12.SOAP12OperationImpl;
import com.ibm.wsdl.factory.WSDLFactoryImpl;

import io.quarkus.runtime.annotations.RegisterForReflection;

/**
 * As classes que a {@code wsdl4j} cria pelo nome.
 *
 * <p>
 * WHY: o executável nativo só leva o que é usado direto ou declarado. Sem elas,
 * a leitura de qualquer WSDL falha, e só no nativo.
 */
@RegisterForReflection(targets = {HTTPAddressImpl.class, HTTPBindingImpl.class,
    HTTPOperationImpl.class, HTTPUrlEncodedImpl.class,
    HTTPUrlReplacementImpl.class, MIMEContentImpl.class, MIMEMimeXmlImpl.class,
    MIMEMultipartRelatedImpl.class, MIMEPartImpl.class, SOAPAddressImpl.class,
    SOAPBindingImpl.class, SOAPBodyImpl.class, SOAPFaultImpl.class,
    SOAPHeaderFaultImpl.class, SOAPHeaderImpl.class, SOAPOperationImpl.class,
    SOAP12AddressImpl.class, SOAP12BindingImpl.class, SOAP12BodyImpl.class,
    SOAP12FaultImpl.class, SOAP12HeaderFaultImpl.class, SOAP12HeaderImpl.class,
    SOAP12OperationImpl.class, WSDLFactoryImpl.class})
final class WsdlLibraryTypes {

  private WsdlLibraryTypes() {
  }
}
