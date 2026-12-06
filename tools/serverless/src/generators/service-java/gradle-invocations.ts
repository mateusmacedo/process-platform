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

// WHY: o consumidor do stream não escolhe runtime no build (só roda na Lambda)
// e usa o núcleo de outro serviço, que já tem os próprios locks; por isso só
// ele é formatado e tem o lock gravado.
export function streamGradleInvocations(
  serviceName: string,
): GradleInvocation[] {
  const app = `:${serviceName}`;
  return [
    [`${app}:spotlessApply`],
    [`${app}:resolveAndLockAll`, '--write-locks'],
  ];
}
