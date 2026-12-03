import { spawnSync } from 'node:child_process';
import { existsSync } from 'node:fs';
import { join } from 'node:path';

import { type GeneratorCallback, logger } from '@nx/devkit';

export type BiomeFormatTaskOptions = {
  readonly workspaceRoot: string;
  readonly projectRoot: string;
};

// WHY: o `formatFiles` do Nx só conhece Prettier e oxfmt, e o repositório
// formata com o Biome (ADR 0007); sem este passo, os arquivos gerados saem fora
// do formato. Sem o Biome do workspace, ou se ele falhar, o gerador só avisa.
export function biomeFormatTask({
  workspaceRoot,
  projectRoot,
}: BiomeFormatTaskOptions): GeneratorCallback {
  return () => {
    const biome = join(workspaceRoot, 'node_modules', '.bin', 'biome');
    const result = existsSync(biome)
      ? spawnSync(biome, ['format', '--write', projectRoot], {
          cwd: workspaceRoot,
          stdio: 'inherit',
        })
      : undefined;
    if (result?.status !== 0) {
      logger.warn(
        `Não foi possível formatar ${projectRoot} com o Biome; rode "pnpm format".`,
      );
    }
  };
}
