import type { Tree } from '@nx/devkit';
import { createTreeWithEmptyWorkspace } from '@nx/devkit/testing';
import { beforeEach, describe, expect, it } from 'vitest';

import { addGradleProjects } from './settings-gradle.js';

const SETTINGS = "rootProject.name = 'playground'\n\n\n";

describe('addGradleProjects', () => {
  let tree: Tree;

  beforeEach(() => {
    tree = createTreeWithEmptyWorkspace();
    tree.write('settings.gradle', SETTINGS);
  });

  it('acrescenta a aplicação e o núcleo no fim do arquivo', () => {
    addGradleProjects(tree, {
      serviceName: 'access',
      projectRoot: 'apps/services/access',
    });

    expect(tree.read('settings.gradle', 'utf-8')).toBe(
      [
        "rootProject.name = 'playground'",
        "include ':access'",
        "project(':access').projectDir =",
        "    file('apps/services/access')",
        "include ':access-core'",
        "project(':access-core').projectDir =",
        "    file('apps/services/access/core')",
        '',
      ].join('\n'),
    );
  });

  it('recusa projeto Gradle que já está incluído', () => {
    tree.write('settings.gradle', `${SETTINGS}include ':access-core'\n`);

    expect(() =>
      addGradleProjects(tree, {
        serviceName: 'access',
        projectRoot: 'apps/services/access',
      }),
    ).toThrow('O projeto Gradle ":access-core" já está no settings.gradle.');
  });

  it('recusa quando a raiz não tem settings.gradle', () => {
    tree.delete('settings.gradle');

    expect(() =>
      addGradleProjects(tree, {
        serviceName: 'access',
        projectRoot: 'apps/services/access',
      }),
    ).toThrow('O settings.gradle da raiz não existe.');
  });
});
