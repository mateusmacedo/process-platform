import type { Tree } from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it } from 'vitest';

import { addGradleProjects, type GradleProject } from './settings-gradle.js';

const SETTINGS = "rootProject.name = 'process-platform'\n\n\n";

const ACCESS_PROJECTS: readonly GradleProject[] = [
  { gradleProject: 'access', directory: 'apps/backend/access' },
  { gradleProject: 'access-core', directory: 'apps/backend/access/core' },
];

describe('addGradleProjects', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTreeWithEmptyWorkspace();
    tree.write('settings.gradle', SETTINGS);
  });

  it('acrescenta os projetos no fim do arquivo, na ordem recebida', () => {
    addGradleProjects(tree, ACCESS_PROJECTS);

    expect(tree.read('settings.gradle', 'utf-8')).toBe(
      [
        "rootProject.name = 'process-platform'",
        "include ':access'",
        "project(':access').projectDir =",
        "    file('apps/backend/access')",
        "include ':access-core'",
        "project(':access-core').projectDir =",
        "    file('apps/backend/access/core')",
        '',
      ].join('\n'),
    );
  });

  it('recusa projeto Gradle que já está incluído', () => {
    tree.write('settings.gradle', `${SETTINGS}include ':access-core'\n`);

    expect(() => addGradleProjects(tree, ACCESS_PROJECTS)).toThrow(
      'O projeto Gradle ":access-core" já está no settings.gradle.',
    );
  });

  it('recusa quando a raiz não tem settings.gradle', () => {
    tree.delete('settings.gradle');

    expect(() => addGradleProjects(tree, ACCESS_PROJECTS)).toThrow(
      'O settings.gradle da raiz não existe.',
    );
  });
});
