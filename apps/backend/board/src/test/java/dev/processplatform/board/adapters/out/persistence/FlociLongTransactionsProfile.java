package dev.processplatform.board.adapters.out.persistence;

import java.util.HashMap;
import java.util.Map;

/**
 * O {@link FlociProfile} com prazos longos para o DynamoDB, para as
 * transações perto do teto de 100 ações.
 *
 * <p>
 * WHY: a tabela do board no Floci local acumula o stream de todas as gravações
 * e passou a custar cerca de 155 ms por ação de transação (medido com o AWS
 * CLI; uma tabela nova com o mesmo desenho responde em menos de 150 ms com 100
 * ações). O teste confere o contrato da transação, e não o prazo do serviço.
 */
public class FlociLongTransactionsProfile extends FlociProfile {

  @Override
  public Map<String, String> getConfigOverrides() {
    Map<String, String> overrides = new HashMap<>(super.getConfigOverrides());
    overrides.put("quarkus.dynamodb.api-call-attempt-timeout", "30s");
    overrides.put("quarkus.dynamodb.api-call-timeout", "60s");
    return overrides;
  }
}
