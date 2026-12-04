import { spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { join } from 'node:path';

import { type GeneratorCallback, logger } from '@nx/devkit';

/** Os argumentos de uma execução do `./gradlew`. */
export type GradleInvocation = readonly string[];

export interface GradleTasksInput {
  readonly workspaceRoot: string;
  readonly projectName: string;
  readonly invocations: readonly GradleInvocation[];
}

// NOTE: os locks só nascem com o Gradle; sem o wrapper da raiz, ou se uma
// execução falhar, o gerador avisa e o projeto continua gerado.
export function gradleTasks({
  workspaceRoot,
  projectName,
  invocations,
}: GradleTasksInput): GeneratorCallback {
  return () => {
    const wrapper = join(workspaceRoot, 'gradlew');
    if (!existsSync(wrapper)) {
      logger.warn(
        `O wrapper ${wrapper} não existe; formate o código e grave os locks do "${projectName}" manualmente.`,
      );
      return;
    }
    for (const args of invocations) {
      const result = spawnSync(wrapper, [...args, '--console=plain'], {
        cwd: workspaceRoot,
        stdio: 'inherit',
      });
      if (result.status !== 0) {
        logger.warn(
          `Não foi possível rodar "./gradlew ${args.join(' ')}"; rode manualmente antes de commitar.`,
        );
        return;
      }
    }
  };
}
