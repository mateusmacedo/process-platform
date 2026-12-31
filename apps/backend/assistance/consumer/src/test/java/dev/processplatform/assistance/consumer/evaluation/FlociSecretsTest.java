package dev.processplatform.assistance.consumer.evaluation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FlociSecretsTest {

  @Test
  void readsFromTheFlociOfThisMachineByDefault() {
    assertEquals(URI.create("http://localhost:4566"),
        FlociSecrets.endpoint(null));
  }

  @ParameterizedTest
  @ValueSource(strings = {"https://secretsmanager.us-east-1.amazonaws.com",
      "http://localhost.example.com:4566", "localhost:4566"})
  void refusesAnAddressOutsideThisMachine(String configured) {
    assertThrows(IllegalStateException.class,
        () -> FlociSecrets.endpoint(configured));
  }
}
