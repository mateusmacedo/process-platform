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
import { biomeFormatTask } from '../shared/biome-format.js';
import { gradleTasks } from '../shared/gradle-tasks.js';
import { resolveJavaPackage } from '../shared/java-package.js';
import {
  addRootDevDependencies,
  addServiceProject,
  normalizeServiceOptions,
} from '../shared/service-project.js';
import { addGradleProjects } from '../shared/settings-gradle.js';
import { serviceGradleInvocations } from './gradle-invocations.js';
import type { ServiceJavaGeneratorSchema } from './schema.js';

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

  addGradleProjects(tree, [
    { gradleProject: service.serviceName, directory: service.projectRoot },
    { gradleProject: coreProject, directory: `${service.projectRoot}/core` },
  ]);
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
        projectName: service.serviceName,
        invocations: serviceGradleInvocations(service.serviceName),
      });

  const formatTask = options.skipFormat
    ? undefined
    : biomeFormatTask({
        workspaceRoot: tree.root,
        projectRoot: service.projectRoot,
      });

  return async () => {
    await installTask?.();
    await gradleTask?.();
    await formatTask?.();
  };
}

export default serviceJavaGenerator;
