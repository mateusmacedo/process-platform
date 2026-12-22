import { join } from 'node:path';

import {
  addProjectConfiguration,
  formatFiles,
  type GeneratorCallback,
  generateFiles,
  offsetFromRoot,
  type Tree,
} from '@nx/devkit';

import { biomeFormatTask } from '../shared/biome-format.js';
import { gradleTasks } from '../shared/gradle-tasks.js';
import { resolveLibJavaPackage } from '../shared/java-package.js';
import { assertProjectRootAvailable } from '../shared/service-project.js';
import { addGradleProjects } from '../shared/settings-gradle.js';
import { libGradleInvocations } from './gradle-invocations.js';
import type { LibJavaGeneratorSchema } from './schema.js';

const templatesDir = join(import.meta.dirname, 'files');

const DEFAULT_BASE_PACKAGE = 'dev.processplatform';
const LIBS_DIRECTORY = 'packages';
const LIB_TAGS: readonly string[] = ['type:lib', 'scope:shared', 'stack:java'];

/** Cria uma lib Java em `packages/<nome>`, incluída no build Gradle da raiz (ADR 0034). */
export async function libJavaGenerator(
  tree: Tree,
  options: LibJavaGeneratorSchema,
): Promise<GeneratorCallback> {
  const libName = options.name;
  const projectRoot = `${LIBS_DIRECTORY}/${libName}`;
  const javaPackage = resolveLibJavaPackage({
    libName,
    basePackage: options.basePackage ?? DEFAULT_BASE_PACKAGE,
  });
  assertProjectRootAvailable({ tree, projectName: libName, projectRoot });

  addGradleProjects(tree, [{ gradleProject: libName, directory: projectRoot }]);
  addProjectConfiguration(tree, libName, {
    root: projectRoot,
    projectType: 'library',
    tags: [...LIB_TAGS],
  });
  generateFiles(tree, templatesDir, projectRoot, {
    libName,
    javaPackage: javaPackage.name,
    javaPackagePath: javaPackage.path,
    offsetFromRoot: offsetFromRoot(projectRoot),
    tmpl: '',
  });

  if (!options.skipFormat) {
    await formatFiles(tree);
  }

  const gradleTask = options.skipGradle
    ? undefined
    : gradleTasks({
        workspaceRoot: tree.root,
        projectName: libName,
        invocations: libGradleInvocations(libName),
      });

  const formatTask = options.skipFormat
    ? undefined
    : biomeFormatTask({ workspaceRoot: tree.root, projectRoot });

  return async () => {
    await gradleTask?.();
    await formatTask?.();
  };
}

export default libJavaGenerator;
