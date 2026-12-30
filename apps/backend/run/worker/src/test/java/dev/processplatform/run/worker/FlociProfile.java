package dev.processplatform.run.worker;

import java.util.HashMap;
import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

/**
 * O worker contra o Floci, o Temporal local e o {@code process} implantado,
 * para os testes de integração (tag {@code floci}): os clientes da AWS no
 * endpoint do Floci com as credenciais fictícias, o cliente OIDC ligado com o
 * client de máquina do {@code run} e o Temporal de verdade, numa fila de
 * tarefas só do teste, para a task do ECS não pegar os workflows dele.
 *
 * <p>
 * NOTE: os endereços, o id do client e o ARN do segredo vêm do ambiente, que
 * o {@code scripts/prove-start.sh} monta a partir do SSM do Floci.
 */
public class FlociProfile implements QuarkusTestProfile {

  public static final String TASK_QUEUE = "run-worker-floci-test";
  private static final String ENDPOINT = "http://localhost:4566";

  /**
   * WHY: a agenda do reconciliador de migrações é uma só no Temporal local, e
   * o worker a regrava na partida; com ela no teste, a agenda do ambiente
   * ficava apontada para a fila do teste depois que ele acabava. As outras duas
   * agendas saem pela chave do perfil {@code test}.
   */
  private static final String ENGINE = "dev.processplatform.run.worker.adapters.out.engine.";

  /**
   * WHY: o Quarkus lê o perfil ao descobrir os testes, também no {@code test},
   * que exclui a tag; sem a variável, o valor diz de onde ela vem, e o teste
   * de integração falha na primeira chamada.
   */
  static String required(String name) {
    return System.getenv().getOrDefault(name,
        "falta-" + name + "-rode-pelo-prove-start");
  }

  @Override
  public Map<String, String> getConfigOverrides() {
    Map<String, String> config = new HashMap<>();
    config.put("quarkus.arc.exclude-types",
        ENGINE + "TestTemporal," + ENGINE + "MigrationReconcileSchedule");
    config.put("run-worker.temporal.address", required("TEMPORAL_ADDRESS"));
    config.put("run-worker.temporal.namespace",
        required("TEMPORAL_NAMESPACE"));
    config.put("run-worker.temporal.task-queue", TASK_QUEUE);
    config.put("run-worker.inbox.enabled", "false");
    config.put("run-worker.projection.table-name", required("RUN_TABLE_NAME"));
    config.put("machine-client.secret-arn",
        required("RUN_MACHINE_SECRET_ARN"));
    config.put("quarkus.rest-client.process.url",
        required("PROCESS_BASE_URL"));
    config.put("quarkus.rest-client.access.url", required("ACCESS_BASE_URL"));
    config.put("quarkus.rest-client.access-status.url",
        required("ACCESS_BASE_URL"));
    config.put("quarkus.oidc-client.enabled", "true");
    config.put("quarkus.oidc-client.auth-server-url",
        required("OAUTH_BASE_URL"));
    config.put("quarkus.oidc-client.client-id",
        required("RUN_MACHINE_CLIENT_ID"));
    for (String client : new String[]{"dynamodb", "secretsmanager"}) {
      config.put("quarkus." + client + ".endpoint-override", ENDPOINT);
      config.put("quarkus." + client + ".aws.region", "us-east-1");
      config.put("quarkus." + client + ".aws.credentials.type", "static");
      config.put("quarkus." + client
          + ".aws.credentials.static-provider.access-key-id", "test");
      config.put("quarkus." + client
          + ".aws.credentials.static-provider.secret-access-key", "test");
    }
    return config;
  }
}
