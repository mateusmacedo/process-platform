import {
  addProjectConfiguration,
  type TargetConfiguration,
  type Tree,
} from '@nx/devkit';

import {
  GO_FMT_CHECK_SCRIPT,
  GO_SOURCE_INPUTS,
  GO_TEST_COMMAND,
  GO_TEST_OUTPUTS,
  goLintCommand,
} from '../../languages/go/resolve-go-targets.js';
import { workerTargets } from '../shared/container-targets.js';
import type { NormalizedService } from '../shared/service-project.js';

export const WORKER_TYPE = 'worker';

export const WORKER_OUTPUT_DIR = '.bin';

// WHY: sem serverless.yml o plugin não infere nada, então o projeto declara
// os alvos; teste e lint são os mesmos comandos dos serviços Go inferidos,
// para o worker e os demais não divergirem. O build gera o binário estático
// que roda no distroless; a imagem compila o seu dentro do Dockerfile.
function goWorkerTargets(
  service: NormalizedService,
): Record<string, TargetConfiguration> {
  const { projectRoot, serviceName } = service;
  return {
    test: {
      executor: 'nx:run-commands',
      cache: true,
      inputs: GO_SOURCE_INPUTS,
      outputs: GO_TEST_OUTPUTS,
      metadata: { description: 'Executa os testes Go' },
      options: { cwd: projectRoot, command: GO_TEST_COMMAND },
    },
    lint: {
      executor: 'nx:run-commands',
      cache: true,
      inputs: [...GO_SOURCE_INPUTS, `{workspaceRoot}/${GO_FMT_CHECK_SCRIPT}`],
      metadata: { description: 'Confere o gofmt e roda o go vet' },
      options: { cwd: projectRoot, command: goLintCommand(projectRoot) },
    },
    build: {
      executor: 'nx:run-commands',
      cache: true,
      inputs: [
        '{projectRoot}/**/*.go',
        '!{projectRoot}/**/*_test.go',
        '{projectRoot}/go.mod',
        '{projectRoot}/go.sum',
        { runtime: 'go version' },
      ],
      outputs: [`{projectRoot}/${WORKER_OUTPUT_DIR}`],
      metadata: { description: 'Compila o binário estático do worker' },
      options: {
        cwd: projectRoot,
        command: `go build -trimpath -buildvcs=false -ldflags "-s -w" -o ${WORKER_OUTPUT_DIR}/${serviceName} ./cmd/${serviceName}`,
        env: { CGO_ENABLED: '0' },
      },
    },
    ...workerTargets(),
  };
}

export function addGoWorkerProject(
  tree: Tree,
  service: NormalizedService,
): void {
  addProjectConfiguration(tree, service.serviceName, {
    root: service.projectRoot,
    projectType: 'application',
    tags: service.tags,
    targets: goWorkerTargets(service),
  });
}
