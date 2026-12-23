package dev.processplatform.task.adapters.out.s3;

import dev.processplatform.task.core.application.service.FakeTaskFileContents;
import io.quarkus.test.Mock;
import jakarta.enterprise.context.ApplicationScoped;

/** O substituto de teste, no lugar do adaptador da AWS. */
@Mock
@ApplicationScoped
public class InMemoryTaskFileContents extends FakeTaskFileContents {
}
