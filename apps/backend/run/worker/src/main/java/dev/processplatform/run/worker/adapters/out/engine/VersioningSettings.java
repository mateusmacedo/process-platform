package dev.processplatform.run.worker.adapters.out.engine;

import java.util.Optional;

import io.smallrye.config.ConfigMapping;

/**
 * O Worker Versioning do worker (ADR 0029): com o build id, que é a tag da
 * imagem, o worker trabalha na versão {@code <deployment>:<build id>}, e cada
 * workflow fica preso à versão em que começou; sem ele, o worker não é
 * versionado (os testes).
 */
@ConfigMapping(prefix = "run-worker.versioning")
public interface VersioningSettings {

  String deploymentName();

  Optional<String> buildId();
}
