import {
  addProjectConfiguration,
  joinPathFragments,
  type TargetConfiguration,
  type Tree,
} from '@nx/devkit';

import {
  DEFAULT_SERVICES_DIRECTORY,
  JAVA_SERVICE_TYPES,
} from '../../shared/constants.js';
import { resolveLibJavaPackage } from '../shared/java-package.js';
import {
  type NormalizedService,
  normalizeServiceOptions,
} from '../shared/service-project.js';
import { addGradleProjects } from '../shared/settings-gradle.js';
import { componentGradleInvocations } from './gradle-invocations.js';
import {
  componentOwner,
  DEFAULT_BASE_PACKAGE,
  type JavaLayout,
} from './java-layout.js';
import type { ServiceJavaGeneratorSchema } from './schema.js';

// NOTE: a rede do docker-compose do infra/local, onde ficam o Floci e o
// Temporal; o worker em container os alcança pelo nome do serviço.
export const LOCAL_DOCKER_NETWORK = 'playground-floci';

const IMAGE_SCRIPT = 'bash tools/container/image.sh';

// WHY: o contexto do build é a raiz do workspace, e o @nx/docker inferiria a
// pasta do projeto; o build do Nx gera artefato que a imagem não usa, por
// isso o docker:build não depende de nada. O docker:run entra na rede do
// infra/local, com as variáveis que o script do projeto lê do SSM.
export function workerTargets(): Record<string, TargetConfiguration> {
  return {
    'docker:build': {
      executor: 'nx:run-commands',
      dependsOn: [],
      options: {
        cwd: '{workspaceRoot}',
        command: `${IMAGE_SCRIPT} build {projectName} {projectRoot}/Dockerfile`,
      },
    },
    'docker:run': {
      executor: 'nx:run-commands',
      dependsOn: ['docker:build'],
      options: {
        cwd: '{workspaceRoot}',
        command: `${IMAGE_SCRIPT} run {projectName} --network ${LOCAL_DOCKER_NETWORK} --env-from {projectRoot}/scripts/container-env.sh`,
      },
    },
    'docker:push-floci': {
      executor: 'nx:run-commands',
      cache: false,
      dependsOn: ['docker:build'],
      options: {
        cwd: '{workspaceRoot}',
        command: `${IMAGE_SCRIPT} push-floci {projectName}`,
      },
    },
  };
}

function rejectStreamParam(options: ServiceJavaGeneratorSchema): void {
  if (options.streamParam !== undefined) {
    throw new Error(
      'A opção "streamParam" só se aplica ao tipo dynamodb-stream.',
    );
  }
}

function addWorkerProject(tree: Tree, service: NormalizedService): void {
  addProjectConfiguration(tree, service.serviceName, {
    root: service.projectRoot,
    projectType: 'application',
    tags: service.tags,
    targets: workerTargets(),
  });
}

export function workerLayout(
  tree: Tree,
  options: ServiceJavaGeneratorSchema,
): JavaLayout {
  rejectStreamParam(options);
  const owner = componentOwner(tree, options);
  const javaPackage = resolveLibJavaPackage({
    libName: options.name,
    basePackage: options.basePackage ?? DEFAULT_BASE_PACKAGE,
  });
  const directory =
    options.directory ??
    joinPathFragments(DEFAULT_SERVICES_DIRECTORY, owner.service, owner.suffix);
  const service = normalizeServiceOptions(
    tree,
    { ...options, directory },
    'java',
    JAVA_SERVICE_TYPES,
  );

  addGradleProjects(tree, [
    { gradleProject: service.serviceName, directory: service.projectRoot },
  ]);
  addWorkerProject(tree, service);

  return {
    service,
    model: {
      ...service.templateModel,
      coreProject: `${owner.service}-core`,
      ownerService: owner.service,
      dockerNetwork: LOCAL_DOCKER_NETWORK,
      javaPackage: javaPackage.name,
      javaPackagePath: javaPackage.path,
    },
    invocations: componentGradleInvocations(service.serviceName),
    usesServerless: false,
  };
}
