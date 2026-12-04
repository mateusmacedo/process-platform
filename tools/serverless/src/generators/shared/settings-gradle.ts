import type { Tree } from '@nx/devkit';

const SETTINGS_FILE = 'settings.gradle';

/** Um projeto Gradle e a pasta dele, relativa à raiz do workspace. */
export interface GradleProject {
  readonly gradleProject: string;
  readonly directory: string;
}

function includeBlock({ gradleProject, directory }: GradleProject): string {
  return [
    `include ':${gradleProject}'`,
    `project(':${gradleProject}').projectDir =`,
    `    file('${directory}')`,
  ].join('\n');
}

/**
 * Inclui os projetos no build Gradle da raiz, na ordem recebida. O nome do
 * projeto Gradle vira o nome do projeto no Nx.
 */
export function addGradleProjects(
  tree: Tree,
  projects: readonly GradleProject[],
): void {
  const current = tree.read(SETTINGS_FILE, 'utf-8');
  if (current === null) {
    throw new Error(
      `O ${SETTINGS_FILE} da raiz não existe. O projeto Java precisa do build Gradle multi-projeto da raiz.`,
    );
  }
  for (const { gradleProject } of projects) {
    if (current.includes(`include ':${gradleProject}'`)) {
      throw new Error(
        `O projeto Gradle ":${gradleProject}" já está no ${SETTINGS_FILE}.`,
      );
    }
  }
  const blocks = projects.map(includeBlock);
  tree.write(SETTINGS_FILE, `${current.trimEnd()}\n${blocks.join('\n')}\n`);
}
