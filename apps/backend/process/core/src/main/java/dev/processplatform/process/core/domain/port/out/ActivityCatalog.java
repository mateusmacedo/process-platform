package dev.processplatform.process.core.domain.port.out;

import java.util.List;

import dev.processplatform.process.core.domain.model.ActivityType;

/**
 * O catálogo das atividades automáticas de {@code packages/contracts} (ADR
 * 0044 e ADR 0031): todas as versões de cada atividade, cada uma uma entrada.
 *
 * <p>
 * NOTE: o catálogo vem com o artefato do serviço e não muda com ele no ar; o
 * adaptador o lê uma vez, e a leitura não espera por I/O.
 */
public interface ActivityCatalog {

  /** As entradas, por nome e versão. */
  List<ActivityType> all();
}
