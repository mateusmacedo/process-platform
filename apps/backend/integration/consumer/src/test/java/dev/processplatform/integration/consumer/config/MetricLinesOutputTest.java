package dev.processplatform.integration.consumer.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class MetricLinesOutputTest {

  private static final String METRICS_CATEGORY = "quarkus.log.category.\"dev.processplatform.metrics\".";
  private static final String EMF_HANDLER = "quarkus.log.handler.console.\"emf\".";

  @Test
  void theMeasuresLeaveAsRawLinesOutsideTheLogJson() throws IOException {
    Properties settings = new Properties();
    try (InputStream file = MetricLinesOutputTest.class
        .getResourceAsStream("/application.properties")) {
      settings.load(file);
    }

    assertEquals("emf", settings.getProperty(METRICS_CATEGORY + "handlers"));
    assertEquals("false",
        settings.getProperty(METRICS_CATEGORY + "use-parent-handlers"));
    assertEquals("INFO", settings.getProperty(METRICS_CATEGORY + "level"));
    assertEquals("%s%n", settings.getProperty(EMF_HANDLER + "format"));
    assertEquals("false",
        settings.getProperty(EMF_HANDLER + "json.enabled"));
  }
}
