import { join } from 'node:path';

import {
  addProjectConfiguration,
  formatFiles,
  type GeneratorCallback,
  generateFiles,
  joinPathFragments,
  type Tree,
} from '@nx/devkit';

import {
  DEFAULT_SERVICES_DIRECTORY,
  JAVA_SERVICE_TYPES,
  SERVERLESS_LOCALSTACK_VERSION,
  SERVERLESS_VERSION,
} from '../../shared/constants.js';
import { biomeFormatTask } from '../shared/biome-format.js';
import { gradleTasks } from '../shared/gradle-tasks.js';
import {
  resolveJavaPackage,
  resolveLibJavaPackage,
} from '../shared/java-package.js';
import {
  addRootDevDependencies,
  addServiceProject,
  normalizeServiceOptions,
} from '../shared/service-project.js';
import { addGradleProjects } from '../shared/settings-gradle.js';
import {
  componentGradleInvocations,
  serviceGradleInvocations,
} from './gradle-invocations.js';
import {
  type ComponentOwner,
  componentOwner,
  DEFAULT_BASE_PACKAGE,
  type JavaLayout,
} from './java-layout.js';
import type { ServiceJavaGeneratorSchema } from './schema.js';
import { workerLayout } from './worker-layout.js';

const templatesDir = join(import.meta.dirname, 'files');

const STREAM_TYPE = 'dynamodb-stream';
const WORKER_TYPE = 'worker';
const STREAM_TIMEOUT_SECONDS = 60;

// WHY: o contrato SSM é /<stage>/<região>/<domínio>/<recurso>/<atributo>; o
// template acrescenta o atributo (name, arn, stream-arn).
const STREAM_PARAM =
  /^[a-z][a-z0-9]*(-[a-z0-9]+)*\/[a-z][a-z0-9]*(-[a-z0-9]+)*$/;

export async function serviceJavaGenerator(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): Promise<GeneratorCallback> {
  const layout = javaLayout(tree, options);
  const { service } = layout;

  generateFiles(
    tree,
    join(templatesDir, service.type),
    service.projectRoot,
    layout.model,
  );

  const installTask = layout.usesServerless
    ? addRootDevDependencies(tree, options, {
        serverless: SERVERLESS_VERSION,
        'serverless-localstack': SERVERLESS_LOCALSTACK_VERSION,
      })
    : undefined;

  if (!options.skipFormat) {
    await formatFiles(tree);
  }

  const gradleTask = options.skipGradle
    ? undefined
    : gradleTasks({
        workspaceRoot: tree.root,
        projectName: service.serviceName,
        invocations: layout.invocations,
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

function javaLayout(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): JavaLayout {
  if (options.type === STREAM_TYPE) {
    return streamLayout(tree, options);
  }
  if (options.type === WORKER_TYPE) {
    return workerLayout(tree, options);
  }
  return httpLayout(tree, options);
}

function rejectComponentOptions(options: ServiceJavaGeneratorSchema): void {
  if (options.service !== undefined || options.streamParam !== undefined) {
    throw new Error(
      'As opções "service" e "streamParam" só se aplicam aos tipos dynamodb-stream e worker.',
    );
  }
}

function httpLayout(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): JavaLayout {
  rejectComponentOptions(options);
  const service = normalizeServiceOptions(
    tree,
    options,
    'java',
    JAVA_SERVICE_TYPES,
  );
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

  return {
    service,
    model: {
      ...service.templateModel,
      coreProject,
      javaPackage: javaPackage.name,
      javaPackagePath: javaPackage.path,
    },
    invocations: serviceGradleInvocations(service.serviceName),
    usesServerless: true,
  };
}

function streamParamOf(
  options: ServiceJavaGeneratorSchema,
  owner: ComponentOwner,
): string {
  const streamParam = options.streamParam ?? `${owner.service}/table`;
  if (!STREAM_PARAM.test(streamParam)) {
    throw new Error(
      `streamParam "${streamParam}" inválido. Use <domínio>/<recurso> em kebab-case, por exemplo board/table.`,
    );
  }
  return streamParam;
}

function streamLayout(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): JavaLayout {
  const owner = componentOwner(tree, options);
  const streamParam = streamParamOf(options, owner);
  const javaPackage = resolveLibJavaPackage({
    libName: options.name,
    basePackage: options.basePackage ?? DEFAULT_BASE_PACKAGE,
  });
  const directory =
    options.directory ??
    joinPathFragments(DEFAULT_SERVICES_DIRECTORY, owner.service, owner.suffix);
  const service = normalizeServiceOptions(
    tree,
    {
      ...options,
      directory,
      timeout: options.timeout ?? STREAM_TIMEOUT_SECONDS,
    },
    'java',
    JAVA_SERVICE_TYPES,
  );

  addGradleProjects(tree, [
    { gradleProject: service.serviceName, directory: service.projectRoot },
  ]);
  addServiceProject(tree, service);

  return {
    service,
    model: {
      ...service.templateModel,
      coreProject: `${owner.service}-core`,
      ownerService: owner.service,
      streamParam,
      javaPackage: javaPackage.name,
      javaPackagePath: javaPackage.path,
    },
    invocations: componentGradleInvocations(service.serviceName),
    usesServerless: true,
  };
}

export default serviceJavaGenerator;
