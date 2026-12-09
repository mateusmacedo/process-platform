import type { ProcessRun } from '@/shared/process/run';

import { useNewerVersion } from '../use-newer-version';

export interface ProcessVersionNoticeProps {
  readonly run: Pick<ProcessRun, 'definitionId' | 'version'>;
}

/**
 * Avisa que o processo ganhou uma versão ativa mais nova depois que a execução começou. A execução não muda de versão: o
 * aviso só explica por que o card segue um desenho diferente do publicado. Sem o catálogo lido, não mostra nada.
 */
export function ProcessVersionNotice({
  run,
}: Readonly<ProcessVersionNoticeProps>) {
  const newer = useNewerVersion({ run });
  if (newer === undefined) {
    return null;
  }
  return (
    <p className="small text-body-secondary mb-2">
      A versão {newer} deste processo já foi publicada. Este card continua na
      versão {run.version}, em que o processo começou.
    </p>
  );
}
