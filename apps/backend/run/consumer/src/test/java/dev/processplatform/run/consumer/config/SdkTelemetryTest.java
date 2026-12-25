package dev.processplatform.run.consumer.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import software.amazon.awssdk.awscore.AwsServiceClientConfiguration;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.eventbridge.EventBridgeAsyncClient;

/** As chamadas ao SDK da AWS saem no trace (ADR 0052). */
@QuarkusTest
class SdkTelemetryTest {

  @Inject
  DynamoDbAsyncClient dynamo;

  @Inject
  EventBridgeAsyncClient events;

  private static void assertTraced(AwsServiceClientConfiguration client) {
    List<String> interceptors = client.overrideConfiguration()
        .executionInterceptors().stream()
        .map(interceptor -> interceptor.getClass().getName()).toList();
    assertTrue(interceptors.stream()
        .anyMatch(name -> name.startsWith("io.opentelemetry.")),
        interceptors.toString());
  }

  @Test
  void tracesTheCallsToTheTableAndToTheBus() {
    assertTraced(dynamo.serviceClientConfiguration());
    assertTraced(events.serviceClientConfiguration());
  }
}
