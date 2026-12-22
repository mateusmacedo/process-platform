import { getProjects, type Tree } from '@nx/devkit';

import type { GradleInvocation } from '../shared/gradle-tasks.js';
import type { NormalizedService } from '../shared/service-project.js';
import type { ServiceJavaGeneratorSchema } from './schema.js';

export const DEFAULT_BASE_PACKAGE = 'dev.processplatform';

/** O que o gerador monta além do serviço normalizado. */
export interface JavaLayout {
  readonly service: NormalizedService;
  readonly model: Record<string, unknown>;
  readonly invocations: GradleInvocation[];
  /** Se a aplicação implanta pelo Serverless (a Lambda); o worker não. */
  readonly usesServerless: boolean;
}

/**
 * O serviço do qual a aplicação faz parte (o consumidor do stream ou o
 * worker) e o resto do nome.
 */
export interface ComponentOwner {
  readonly service: string;
  readonly suffix: string;
}

export function componentOwner(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): ComponentOwner {
  const owner = options.service;
  if (owner === undefined) {
    throw new Error(
      `O tipo ${options.type} pede a opção "service": o serviço Java cujo núcleo a aplicação usa.`,
    );
  }
  const prefix = `${owner}-`;
  if (!options.name.startsWith(prefix) || options.name === prefix) {
    throw new Error(
      `O nome da aplicação precisa começar por "${prefix}", como ${prefix}consumer.`,
    );
  }
  const coreProject = `${owner}-core`;
  if (!getProjects(tree).has(coreProject)) {
    throw new Error(
      `O núcleo "${coreProject}" não existe. Gere o serviço ${owner} antes da aplicação.`,
    );
  }
  return { service: owner, suffix: options.name.slice(prefix.length) };
}
