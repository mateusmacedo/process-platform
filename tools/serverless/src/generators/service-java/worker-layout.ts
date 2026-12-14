import {
  addProjectConfiguration,
  joinPathFragments,
  type Tree,
} from '@nx/devkit';

import {
  DEFAULT_SERVICES_DIRECTORY,
  JAVA_SERVICE_TYPES,
} from '../../shared/constants.js';
import {
  LOCAL_DOCKER_NETWORK,
  workerTargets,
} from '../shared/container-targets.js';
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
