import { join } from 'node:path';

import {
  addProjectConfiguration,
  formatFiles,
  type GeneratorCallback,
  generateFiles,
  type Tree,
} from '@nx/devkit';

import {
  SERVERLESS_LOCALSTACK_VERSION,
  SERVERLESS_VERSION,
} from '../../shared/constants.js';
import {
  addRootDevDependencies,
  addServiceProject,
  normalizeServiceOptions,
} from '../shared/service-project.js';
import { gradleTasks } from './gradle-tasks.js';
import { resolveJavaPackage } from './java-package.js';
import type { ServiceJavaGeneratorSchema } from './schema.js';
import { addGradleProjects } from './settings-gradle.js';

const templatesDir = join(import.meta.dirname, 'files');

const DEFAULT_BASE_PACKAGE = 'dev.playground';

export async function serviceJavaGenerator(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): Promise<GeneratorCallback> {
  if (options.type !== undefined && options.type !== 'http') {
    throw new Error(
      `Tipo "${options.type}" não suportado em Java. Só existe o modelo http.`,
    );
  }
  const service = normalizeServiceOptions(tree, options, 'java');
  const javaPackage = resolveJavaPackage({
    serviceName: service.serviceName,
    basePackage: options.basePackage ?? DEFAULT_BASE_PACKAGE,
  });
  const coreProject = `${service.serviceName}-core`;

  addGradleProjects(tree, {
    serviceName: service.serviceName,
    projectRoot: service.projectRoot,
  });
  addServiceProject(tree, service);
  addProjectConfiguration(tree, coreProject, {
    root: `${service.projectRoot}/core`,
    projectType: 'library',
    tags: ['type:lib', 'stack:java'],
  });

  generateFiles(tree, templatesDir, service.projectRoot, {
    ...service.templateModel,
    coreProject,
    javaPackage: javaPackage.name,
    javaPackagePath: javaPackage.path,
  });

  const installTask = addRootDevDependencies(tree, options, {
    serverless: SERVERLESS_VERSION,
    'serverless-localstack': SERVERLESS_LOCALSTACK_VERSION,
  });

  if (!options.skipFormat) {
    await formatFiles(tree);
  }

  const gradleTask = options.skipGradle
    ? undefined
    : gradleTasks({
        workspaceRoot: tree.root,
        serviceName: service.serviceName,
      });

  return async () => {
    await installTask?.();
    await gradleTask?.();
  };
}

export default serviceJavaGenerator;
