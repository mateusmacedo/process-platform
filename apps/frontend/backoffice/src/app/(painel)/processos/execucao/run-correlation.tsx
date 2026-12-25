import { useMemo } from 'react';

import type { RunData } from '@/shared/api/run-contract';

import { CorrelationKeys } from '../correlation-keys';
import { versionDeclarations } from './version-declarations';

export interface RunCorrelationProps {
  readonly run: RunData;
  /** O desenho da versão da execução, no texto em que o editor o publica. */
  readonly documentText: string;
}

/** As chaves de correlação da execução, com os nomes que as definições da versão dão. */
export function RunCorrelation({
  run,
  documentText,
}: Readonly<RunCorrelationProps>) {
  const declarations = useMemo(
    () => versionDeclarations(documentText),
    [documentText],
  );
  return (
    <CorrelationKeys
      className="mt-3"
      declarations={declarations}
      readings={run.correlationKeys}
      withoutValueNote="A execução só recebe a mensagem endereçada a ela: registre-a na etapa que a espera."
    />
  );
}
