package dev.processplatform.assistance.consumer.adapters.in.queue;

import java.util.HashMap;
import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/** Escolhe o handler da função e aponta o SQS para o {@link FakeSqs}. */
public abstract class QueueProfile implements QuarkusTestProfile {

  private final String handler;

  QueueProfile(String handler) {
    this.handler = handler;
  }

  @Override
  public Map<String, String> getConfigOverrides() {
    String endpoint = FakeSqs.serve();
    Map<String, String> config = new HashMap<>();
    config.put("quarkus.lambda.handler", handler);
    config.put("quarkus.sqs.endpoint-override", endpoint);
    config.put("quarkus.sqs.devservices.enabled", "false");
    config.put("quarkus.sqs.aws.credentials.type", "static");
    config.put("quarkus.sqs.aws.credentials.static-provider.access-key-id",
        "test");
    config.put("quarkus.sqs.aws.credentials.static-provider.secret-access-key",
        "test");
    config.put("assistance.suggestions-queue-url",
        endpoint + "/000000000000/suggestions");
    return config;
  }

  public static class Suggestions extends QueueProfile {

    public Suggestions() {
      super("suggestions");
    }
  }

  public static class Inbox extends QueueProfile {

    public Inbox() {
      super("inbox");
    }
  }
}
