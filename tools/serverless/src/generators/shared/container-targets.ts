import type { TargetConfiguration } from '@nx/devkit';

const IMAGE_SCRIPT = 'bash tools/container/image.sh';

// WHY: o contexto do build é a raiz do workspace, e o @nx/docker inferiria a
// pasta do projeto; o build do Nx gera artefato que a imagem não usa, por
// isso o docker:build não depende de nada. O docker:run não roda a imagem no
// host (ADR 0050): publica no ECR do Floci e aplica o env services, onde o
// worker sobe como serviço ECS.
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
      cache: false,
      dependsOn: ['docker:push-floci'],
      options: {
        cwd: '{workspaceRoot}',
        command: 'pnpm nx run infra-local-services:apply',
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
