import { join } from 'node:path';

import {
  formatFiles,
  type GeneratorCallback,
  generateFiles,
  type Tree,
} from '@nx/devkit';

import {
  AWS_LAMBDA_GO_API_PROXY_VERSION,
  AWS_LAMBDA_GO_VERSION,
  GO_ARCHITECTURES,
  GO_RUNTIME,
  GO_SERVICE_TYPES,
  GO_TO_AWS_ARCH,
  SERVERLESS_LOCALSTACK_VERSION,
  SERVERLESS_VERSION,
} from '../../shared/constants.js';
import type { GoArch } from '../../shared/types.js';
import { biomeFormatTask } from '../shared/biome-format.js';
import { LOCAL_DOCKER_NETWORK } from '../shared/container-targets.js';
import {
  addRootDevDependencies,
  addServiceProject,
  type NormalizedService,
  normalizeServiceOptions,
} from '../shared/service-project.js';
import { goModTidyTask } from './go-mod-tidy.js';
import type { ServiceGoGeneratorSchema } from './schema.js';
import { addGoWorkerProject, WORKER_TYPE } from './worker-layout.js';

const templatesDir = join(import.meta.dirname, 'files');

interface GoServiceInput {
  readonly tree: Tree;
  readonly service: NormalizedService;
  readonly options: ServiceGoGeneratorSchema;
  readonly architecture: GoArch;
}

export async function serviceGoGenerator(
  tree: Tree,
  options: ServiceGoGeneratorSchema,
): Promise<GeneratorCallback> {
  const service = normalizeServiceOptions(
    tree,
    options,
    'go',
    GO_SERVICE_TYPES,
  );
  const architecture = options.architecture ?? 'arm64';
  if (!GO_ARCHITECTURES.includes(architecture)) {
    throw new Error(
      `Arquitetura "${architecture}" não suportada. Use: ${GO_ARCHITECTURES.join(', ')}.`,
    );
  }

  const input = { tree, service, options, architecture };
  const installTask =
    service.type === WORKER_TYPE
      ? generateWorker(input)
      : generateServerless(input);

  if (!options.skipFormat) {
    await formatFiles(tree);
  }

  const tidyTask = options.skipGoModTidy
    ? undefined
    : goModTidyTask(join(tree.root, service.projectRoot));

  const formatTask = options.skipFormat
    ? undefined
    : biomeFormatTask({
        workspaceRoot: tree.root,
        projectRoot: service.projectRoot,
      });

  return async () => {
    await installTask?.();
    await tidyTask?.();
    await formatTask?.();
  };
}

function baseModel({
  service,
  options,
}: GoServiceInput): Record<string, unknown> {
  return {
    ...service.templateModel,
    goVersion: options.goVersion ?? '1.26',
    modulePath: options.modulePath ?? service.projectRoot,
  };
}

function generateServerless(
  input: GoServiceInput,
): GeneratorCallback | undefined {
  const { tree, service, options, architecture } = input;
  addServiceProject(tree, service);

  const model = {
    ...baseModel(input),
    runtime: GO_RUNTIME,
    awsLambdaGoVersion: AWS_LAMBDA_GO_VERSION,
    awsLambdaGoApiProxyVersion: AWS_LAMBDA_GO_API_PROXY_VERSION,
    awsArchitecture: GO_TO_AWS_ARCH[architecture],
  };
  generateFiles(tree, join(templatesDir, 'common'), service.projectRoot, model);
  generateFiles(
    tree,
    join(templatesDir, service.type),
    service.projectRoot,
    model,
  );

  return addRootDevDependencies(tree, options, {
    serverless: SERVERLESS_VERSION,
    'serverless-localstack': SERVERLESS_LOCALSTACK_VERSION,
  });
}

// WHY: o worker é só container (ADR 0008): sem serverless.yml, sem a lib da
// Lambda e sem o Serverless Framework na raiz; o molde dele não usa os
// arquivos comuns, que são do modo Lambda.
function generateWorker(input: GoServiceInput): undefined {
  const { tree, service } = input;
  addGoWorkerProject(tree, service);
  generateFiles(tree, join(templatesDir, WORKER_TYPE), service.projectRoot, {
    ...baseModel(input),
    dockerNetwork: LOCAL_DOCKER_NETWORK,
  });
  return undefined;
}

export default serviceGoGenerator;
