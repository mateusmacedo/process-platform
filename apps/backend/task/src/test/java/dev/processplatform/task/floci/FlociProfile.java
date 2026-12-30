package dev.processplatform.task.floci;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/** A aplicação ligada à tabela e ao bucket do Floci, sem os substitutos. */
public class FlociProfile implements QuarkusTestProfile {

  static final String TABLE = "process-platform-local-task";
  static final String BUCKET = "process-platform-local-task-files";

  private static final String ENDPOINT = "http://localhost:4566";
  private static final String FLOCI_CREDENTIAL = "test";
  private static final String FAKES = "InMemoryTasks,InMemoryReceipts,"
      + "InMemoryChanges,InMemoryTaskActivities,InMemoryTaskFiles,"
      + "InMemoryTaskFileContents,InMemoryFieldCheckReceipts";

  @Override
  public Map<String, String> getConfigOverrides() {
    return Map.ofEntries(Map.entry("task.table-name", TABLE),
        Map.entry("task.files-bucket", BUCKET),
        Map.entry("quarkus.dynamodb.endpoint-override", ENDPOINT),
        Map.entry("quarkus.dynamodb.aws.credentials.type", "static"),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.access-key-id",
            FLOCI_CREDENTIAL),
        Map.entry(
            "quarkus.dynamodb.aws.credentials.static-provider.secret-access-key",
            FLOCI_CREDENTIAL),
        Map.entry("quarkus.s3.endpoint-override", ENDPOINT),
        Map.entry("quarkus.s3.path-style-access", "true"),
        Map.entry("quarkus.s3.aws.credentials.type", "static"),
        Map.entry("quarkus.s3.aws.credentials.static-provider.access-key-id",
            FLOCI_CREDENTIAL),
        Map.entry(
            "quarkus.s3.aws.credentials.static-provider.secret-access-key",
            FLOCI_CREDENTIAL),
        Map.entry("quarkus.arc.exclude-types", FAKES));
  }
}
