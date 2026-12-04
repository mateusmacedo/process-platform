import type { GradleInvocation } from '../shared/gradle-tasks.js';

// WHY: o Spotless vem antes do lock porque o nome da lib muda a quebra de
// linha do código gerado.
export function libGradleInvocations(libName: string): GradleInvocation[] {
  const lib = `:${libName}`;
  return [
    [`${lib}:spotlessApply`],
    [`${lib}:resolveAndLockAll`, '--write-locks'],
  ];
}
