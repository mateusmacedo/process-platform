package dev.processplatform.task.adapters.in.rest;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import jakarta.ws.rs.ConstrainedTo;
import jakarta.ws.rs.RuntimeType;
import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.ReaderInterceptor;
import jakarta.ws.rs.ext.ReaderInterceptorContext;

/**
 * Guarda o corpo como chegou, antes de virar objeto, para o hash da chave de
 * idempotência; o corpo segue intacto para a leitura do JSON.
 *
 * <p>
 * WHY: só no servidor. Sem a restrição, o Quarkus aplica o interceptador também
 * à resposta dos clientes REST, que pode chegar sem o contexto do pedido.
 */
@Provider
@ConstrainedTo(RuntimeType.SERVER)
public class BodyCapture implements ReaderInterceptor {

  private final IncomingRequest incoming;

  BodyCapture(IncomingRequest incoming) {
    this.incoming = incoming;
  }

  @Override
  public Object aroundReadFrom(ReaderInterceptorContext context)
      throws IOException {
    byte[] body = context.getInputStream().readAllBytes();
    incoming.body(body);
    context.setInputStream(new ByteArrayInputStream(body));
    return context.proceed();
  }
}
