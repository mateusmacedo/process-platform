import { spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { join } from 'node:path';

import { type GeneratorCallback, logger } from '@nx/devkit';

export interface GradleTasksInput {
  readonly workspaceRoot: string;
  readonly serviceName: string;
}

// WHY: o Spotless vem antes dos locks porque o nome do serviço muda a quebra de
// linha do código gerado; o lock do modo container é outro arquivo, gravado
// numa segunda execução, com outro grafo de dependências.
function gradleInvocations(serviceName: string): string[][] {
  const app = `:${serviceName}`;
  const core = `:${serviceName}-core`;
  return [
    [`${app}:spotlessApply`, `${core}:spotlessApply`],
    [`${app}:resolveAndLockAll`, `${core}:resolveAndLockAll`, '--write-locks'],
    [`${app}:resolveAndLockAll`, '-Pruntime=container', '--write-locks'],
  ];
}

// NOTE: os locks só nascem com o Gradle; sem o wrapper da raiz, ou se uma
// execução falhar, o gerador avisa e o serviço continua gerado.
export function gradleTasks({
  workspaceRoot,
  serviceName,
}: GradleTasksInput): GeneratorCallback {
  return () => {
    const wrapper = join(workspaceRoot, 'gradlew');
    if (!existsSync(wrapper)) {
      logger.warn(
        `O wrapper ${wrapper} não existe; formate o código e grave os locks do "${serviceName}" manualmente.`,
      );
      return;
    }
    for (const args of gradleInvocations(serviceName)) {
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
