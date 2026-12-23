package dev.processplatform.task.adapters.out.persistence;

import dev.processplatform.task.core.application.service.FakeTaskFiles;
import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/** O substituto de teste, no lugar do adaptador da AWS. */
@Mock
@ApplicationScoped
public class InMemoryTaskFiles extends FakeTaskFiles {
}
