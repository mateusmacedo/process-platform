import { CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

export const OVERRIDE_PERMISSION = 'executions:override-check';
export const MIN_JUSTIFICATION = 10;
export const MAX_JUSTIFICATION = 500;

export interface Override {
  readonly justification: string;
  /** A pessoa confirmou que quer concluir mesmo assim. */
  readonly confirmed: boolean;
}

export const NO_OVERRIDE: Override = { justification: '', confirmed: false };

/** Se o texto, sem os espaços das pontas, tem o tamanho que o serviço aceita. */
export function isJustified(justification: string): boolean {
  const { length } = justification.trim();
  return length >= MIN_JUSTIFICATION && length <= MAX_JUSTIFICATION;
}

export interface OverrideBlockProps {
  /** Se quem resolve tem a permissão de passar por cima da conferência. */
  readonly allowed: boolean;
  readonly override: Override;
  readonly onChange: (override: Override) => void;
}

/**
 * O que fazer quando a conferência barra a confirmação: quem tem a permissão pode concluir mesmo assim, com
 * justificativa e confirmação; os demais ficam sabendo a quem pedir.
 */
export function OverrideBlock({
  allowed,
  override,
  onChange,
}: Readonly<OverrideBlockProps>) {
  const id = useId();
  const hintId = `${id}-hint`;
  if (!allowed) {
    return (
      <p className="small mb-0">
        Só quem tem a permissão "Concluir sem a conferência por API" pode
        concluir mesmo assim. Peça à administração do espaço.
      </p>
    );
  }
  return (
    <fieldset className="border rounded p-2 d-grid gap-1">
      <legend className="float-none w-auto px-1 fs-6 mb-0">
        Concluir mesmo assim
      </legend>
      <CFormTextarea
        id={`${id}-justification`}
        label="Justificativa"
        rows={2}
        maxLength={MAX_JUSTIFICATION}
        aria-required
        aria-describedby={hintId}
        value={override.justification}
        onChange={(event) =>
          onChange({ ...override, justification: event.target.value })
        }
      />
      <div id={hintId} className="form-text">
        De {MIN_JUSTIFICATION} a {MAX_JUSTIFICATION} caracteres. Fica no
        histórico da execução: não escreva dado pessoal.
      </div>
      <CheckField
        id={`${id}-confirm`}
        label="Confirmo concluir sem a conferência por API"
        checked={override.confirmed}
        onChange={(confirmed) => onChange({ ...override, confirmed })}
      />
    </fieldset>
  );
}
