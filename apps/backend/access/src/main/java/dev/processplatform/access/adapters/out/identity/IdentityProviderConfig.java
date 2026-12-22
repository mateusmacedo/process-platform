package dev.processplatform.access.adapters.out.identity;

import io.quarkus.arc.Unremovable;
import io.smallrye.config.ConfigMapping;

/**
 * NOTE: o pool onde as pessoas são administradas e o emissor que o par
 * emissor e {@code sub} guarda como vínculo (ADR 0021, decisão 8); os dois
 * vêm do ambiente, e o serviço não parte sem eles.
 */
@Unremovable
@ConfigMapping(prefix = "access.identity")
public interface IdentityProviderConfig {

  String userPoolId();

  String issuer();
}
