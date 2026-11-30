import type { Tree } from '@nx/devkit';

const SETTINGS_FILE = 'settings.gradle';

export interface GradleProjectsInput {
  readonly serviceName: string;
  readonly projectRoot: string;
}

function includeBlock({
  gradleProject,
  directory,
}: {
  gradleProject: string;
  directory: string;
}): string {
  return [
    `include ':${gradleProject}'`,
    `project(':${gradleProject}').projectDir =`,
    `    file('${directory}')`,
  ].join('\n');
}

/**
 * Inclui a aplicação e o núcleo no build Gradle da raiz. O nome do projeto
 * Gradle vira o nome do projeto no Nx, então ele precisa ser o do serviço.
 */
export function addGradleProjects(
  tree: Tree,
  { serviceName, projectRoot }: GradleProjectsInput,
): void {
  const current = tree.read(SETTINGS_FILE, 'utf-8');
  if (current === null) {
    throw new Error(
      `O ${SETTINGS_FILE} da raiz não existe. O serviço Java precisa do build Gradle multi-projeto da raiz.`,
    );
  }
  const coreProject = `${serviceName}-core`;
  for (const gradleProject of [serviceName, coreProject]) {
    if (current.includes(`include ':${gradleProject}'`)) {
      throw new Error(
        `O projeto Gradle ":${gradleProject}" já está no ${SETTINGS_FILE}.`,
      );
    }
  }
  const blocks = [
    includeBlock({ gradleProject: serviceName, directory: projectRoot }),
    includeBlock({
      gradleProject: coreProject,
      directory: `${projectRoot}/core`,
    }),
  ];
  tree.write(SETTINGS_FILE, `${current.trimEnd()}\n${blocks.join('\n')}\n`);
}
