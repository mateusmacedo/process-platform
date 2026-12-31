package dev.processplatform.assistance.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class InferenceLibrarySilenceTest {

  // WHY: a biblioteca registra a exceção inteira, e a mensagem HTTP traz o corpo
  // da resposta do fornecedor.
  @Test
  void turnsTheLibraryLogOff() throws IOException {
    Properties properties = new Properties();
    try (InputStream file = Thread.currentThread().getContextClassLoader()
        .getResourceAsStream("application.properties")) {
      properties.load(file);
    }

    assertEquals("OFF", properties
        .getProperty("quarkus.log.category.\"dev.langchain4j\".level"));
  }
}
