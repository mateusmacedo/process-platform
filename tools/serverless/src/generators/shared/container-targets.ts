import type { TargetConfiguration } from '@nx/devkit';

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
