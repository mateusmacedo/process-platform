import type { GradleInvocation } from '../shared/gradle-tasks.js';

// WHY: o Spotless vem antes dos locks porque o nome do serviço muda a quebra de
// linha do código gerado; o lock do modo container é outro arquivo, gravado
// numa segunda execução, com outro grafo de dependências.
export function serviceGradleInvocations(
  serviceName: string,
): GradleInvocation[] {
  const app = `:${serviceName}`;
  const core = `:${serviceName}-core`;
  return [
    [`${app}:spotlessApply`, `${core}:spotlessApply`],
    [`${app}:resolveAndLockAll`, `${core}:resolveAndLockAll`, '--write-locks'],
    [`${app}:resolveAndLockAll`, '-Pruntime=container', '--write-locks'],
  ];
}
