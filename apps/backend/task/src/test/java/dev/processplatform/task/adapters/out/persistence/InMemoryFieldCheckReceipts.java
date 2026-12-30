package dev.processplatform.task.adapters.out.persistence;

import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/** O fake dos recibos das conferências do núcleo, como bean da aplicação. */
@Mock
@ApplicationScoped
public class InMemoryFieldCheckReceipts
    extends
      dev.processplatform.task.core.application.service.InMemoryFieldCheckReceipts {
}
