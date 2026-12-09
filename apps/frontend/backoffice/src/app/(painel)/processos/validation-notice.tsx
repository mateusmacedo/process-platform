import { CButton } from '@coreui/react';

import type { EditorValidation } from './use-document-validation';

export interface ValidationNoticeProps {
  readonly validation: EditorValidation;
}

/** A validação não voltou: a edição continua, e os problemas mostrados podem estar desatualizados. */
export function ValidationNotice({
  validation,
}: Readonly<ValidationNoticeProps>) {
  if (validation.status !== 'failed') {
    return null;
  }
  return (
    <div
      role="alert"
      className="d-flex flex-wrap align-items-center gap-2 small mb-2"
    >
      <span>
        {`Não foi possível validar o processo agora. ${validation.failure ?? ''} A edição continua, mas os problemas mostrados podem estar desatualizados.`}
      </span>
      <CButton
        color="primary"
        variant="outline"
        size="sm"
        type="button"
        onClick={validation.retry}
      >
        Tentar de novo
      </CButton>
    </div>
  );
}
