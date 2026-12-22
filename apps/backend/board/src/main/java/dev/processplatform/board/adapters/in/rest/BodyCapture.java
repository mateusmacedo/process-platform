package dev.processplatform.board.adapters.in.rest;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import jakarta.ws.rs.ext.Provider;
import jakarta.ws.rs.ext.ReaderInterceptor;
import jakarta.ws.rs.ext.ReaderInterceptorContext;

/**
 * Guarda o corpo como chegou, antes de virar objeto, para o hash da chave de
 * idempotência; o corpo segue intacto para a leitura do JSON.
 */
@Provider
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
