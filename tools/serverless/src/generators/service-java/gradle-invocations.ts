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

// WHY: o consumidor do stream e o worker não escolhem runtime no build (um só
// roda na Lambda, o outro só em container) e usam o núcleo do serviço do qual
// fazem parte, que já tem os próprios locks; por isso só a aplicação nova é
// formatada e tem o lock gravado.
export function componentGradleInvocations(
  serviceName: string,
): GradleInvocation[] {
  const app = `:${serviceName}`;
  return [
    [`${app}:spotlessApply`],
    [`${app}:resolveAndLockAll`, '--write-locks'],
  ];
}
