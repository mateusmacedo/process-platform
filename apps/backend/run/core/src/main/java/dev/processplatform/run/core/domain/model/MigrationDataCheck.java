package dev.processplatform.run.core.domain.model;

import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMigrationData;

/**
 * Confere os dados levados contra a versão de destino (P47). A recusa volta
 * como {@link MigrationBlock#DATA_INVALID} ou
 * {@link MigrationBlock#DATA_MISSING}.
 *
 * <p>
 * WHY: a validação de valores e de expressões é do {@code process-graph}, que
 * ainda não expõe ponto público para isso; até lá, a análise não migra nada
 * sem este verificador ligado.
 */
public interface MigrationDataCheck {

  /** A recusa dos dados levados, pelo endereço de cada etapa no destino. */
  Optional<MigrationBlock> refusal(RunLevel target,
      Map<String, RunMigrationData.Carried> carried);
}
