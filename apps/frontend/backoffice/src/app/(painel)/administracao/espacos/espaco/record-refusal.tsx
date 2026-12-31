import { accessErrorMessage } from '@/shared/api/access-api';
import type { ApiError } from '@/shared/api/api-result';

import { isStaleRevision } from './stale-reading';

export interface RecordRefusalProps {
  readonly error: ApiError | null;
  /** O que o registro tem agora, lido de novo; só aparece quando a recusa é de revisão velha. */
  readonly current: string;
}

/** O aviso de recusa de uma gravação. `role="alert"` anuncia o texto ao leitor de tela. */
export function RecordRefusal({
  error,
  current,
}: Readonly<RecordRefusalProps>) {
  if (error === null) {
    return null;
  }
  return (
    <div className="alert alert-danger mt-2 mb-0" role="alert">
      {accessErrorMessage(error)}
      {isStaleRevision(error) && (
        <span className="d-block mt-1">Valor atual: {current}</span>
      )}
    </div>
  );
}
