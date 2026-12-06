import { join } from 'node:path';

import {
  addProjectConfiguration,
  formatFiles,
  type GeneratorCallback,
  generateFiles,
  getProjects,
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
import { type GradleInvocation, gradleTasks } from '../shared/gradle-tasks.js';
import {
  resolveJavaPackage,
  resolveLibJavaPackage,
} from '../shared/java-package.js';
import {
  addRootDevDependencies,
  addServiceProject,
  type NormalizedService,
  normalizeServiceOptions,
} from '../shared/service-project.js';
import { addGradleProjects } from '../shared/settings-gradle.js';
import {
  serviceGradleInvocations,
  streamGradleInvocations,
} from './gradle-invocations.js';
import type { ServiceJavaGeneratorSchema } from './schema.js';

const templatesDir = join(import.meta.dirname, 'files');

const DEFAULT_BASE_PACKAGE = 'dev.playground';
const STREAM_TYPE = 'dynamodb-stream';
const STREAM_TIMEOUT_SECONDS = 60;

// WHY: o contrato SSM é /<stage>/<região>/<domínio>/<recurso>/<atributo>; o
// template acrescenta o atributo (name, arn, stream-arn).
const STREAM_PARAM =
  /^[a-z][a-z0-9]*(-[a-z0-9]+)*\/[a-z][a-z0-9]*(-[a-z0-9]+)*$/;

/** O que o gerador monta além do serviço normalizado. */
interface JavaLayout {
  readonly service: NormalizedService;
  readonly model: Record<string, unknown>;
  readonly invocations: GradleInvocation[];
}

/** O serviço do qual o consumidor do stream faz parte e o resto do nome. */
interface StreamOwner {
  readonly service: string;
  readonly suffix: string;
}

export async function serviceJavaGenerator(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): Promise<GeneratorCallback> {
  const layout =
    options.type === STREAM_TYPE
      ? streamLayout(tree, options)
      : httpLayout(tree, options);
  const { service } = layout;

  generateFiles(
    tree,
    join(templatesDir, service.type),
    service.projectRoot,
    layout.model,
  );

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

function rejectStreamOptions(options: ServiceJavaGeneratorSchema): void {
  if (options.service !== undefined || options.streamParam !== undefined) {
    throw new Error(
      'As opções "service" e "streamParam" só se aplicam ao tipo dynamodb-stream.',
    );
  }
}

function httpLayout(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): JavaLayout {
  rejectStreamOptions(options);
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
  };
}

function streamOwner(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): StreamOwner {
  const owner = options.service;
  if (owner === undefined) {
    throw new Error(
      'O tipo dynamodb-stream pede a opção "service": o serviço Java cujo núcleo a aplicação usa.',
    );
  }
  const prefix = `${owner}-`;
  if (!options.name.startsWith(prefix) || options.name === prefix) {
    throw new Error(
      `O nome do consumidor precisa começar por "${prefix}", como ${prefix}consumer.`,
    );
  }
  const coreProject = `${owner}-core`;
  if (!getProjects(tree).has(coreProject)) {
    throw new Error(
      `O núcleo "${coreProject}" não existe. Gere o serviço ${owner} antes do consumidor.`,
    );
  }
  return { service: owner, suffix: options.name.slice(prefix.length) };
}

function streamParamOf(
  options: ServiceJavaGeneratorSchema,
  owner: StreamOwner,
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
  const owner = streamOwner(tree, options);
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
    invocations: streamGradleInvocations(service.serviceName),
  };
}

export default serviceJavaGenerator;
