import { CButton } from '@coreui/react';
import { useState } from 'react';

import type { OfferedStep } from '../model/data-catalog';
import { INPUT_ROOT, STEPS_ROOT } from '../model/expression-roots';
import type { DataPick } from '../model/pinned-keys';

export interface AvailableDataProps {
  /** Blocos anteriores e o que cada um oferece. */
  readonly steps: readonly OfferedStep[];
  /** Entradas do subprocesso dono do canvas; no processo principal, as que os blocos dele já leem da chamada. */
  readonly inputs: readonly string[];
  /** O canvas é o do processo: a entrada só chega quando outro processo o chama. */
  readonly fromCall?: boolean;
  /** O que dizer quando não há dado a oferecer; sem ele, o texto de um bloco sem blocos antes. */
  readonly emptyText?: string;
  /** Avisa o dado copiado, para o editor fixar as chaves que a expressão passa a citar. */
  readonly onPick: (pick: DataPick) => void;
}

interface ReferenceRowProps {
  readonly reference: string;
  readonly label: string;
  readonly copied: boolean;
  readonly onCopy: () => void;
}

function ReferenceRow({
  reference,
  label,
  copied,
  onCopy,
}: Readonly<ReferenceRowProps>) {
  return (
    <li className="d-flex align-items-center justify-content-between gap-2">
      <span className="small text-break">
        <code>{reference}</code>
        <span className="text-body-secondary"> {label}</span>
      </span>
      <CButton
        color="secondary"
        variant="ghost"
        size="sm"
        aria-label={`Copiar ${reference}`}
        onClick={onCopy}
      >
        {copied ? 'Copiado' : 'Copiar'}
      </CButton>
    </li>
  );
}

const NO_PREVIOUS_DATA =
  'Nenhum bloco anterior oferece dados. Um bloco oferece os campos que tem, o caminho que seguiu ou as saídas do subprocesso.';

/**
 * Dados que as expressões deste bloco podem ler: os dos blocos por onde o fluxo passa antes e, dentro de um
 * subprocesso, as entradas dele. Copiar põe a referência na área de transferência, pronta para colar numa expressão.
 *
 * WHY: a área de transferência pode ser negada pelo navegador; a referência continua visível para digitar.
 */
export function AvailableData({
  steps,
  inputs,
  fromCall = false,
  emptyText = NO_PREVIOUS_DATA,
  onPick,
}: Readonly<AvailableDataProps>) {
  const [copied, setCopied] = useState<string | null>(null);
  const offering = steps.filter((step) => step.data.length > 0);

  function copy(reference: string) {
    setCopied(reference);
    void navigator.clipboard?.writeText(reference).catch(() => undefined);
  }

  return (
    <details className="mb-3">
      <summary className="fs-6 fw-semibold">Dados disponíveis</summary>
      {offering.length === 0 && inputs.length === 0 ? (
        <p className="small text-body-secondary mt-2 mb-0">{emptyText}</p>
      ) : null}
      {inputs.length > 0 ? (
        <>
          <p className="small fw-semibold mt-2 mb-1">
            {fromCall ? 'Entradas da chamada' : 'Entradas do subprocesso'}
          </p>
          <ul className="list-unstyled d-grid gap-1 mb-0">
            {inputs.map((key) => {
              const reference = `${INPUT_ROOT}.${key}`;
              return (
                <ReferenceRow
                  key={reference}
                  reference={reference}
                  label=""
                  copied={copied === reference}
                  onCopy={() => copy(reference)}
                />
              );
            })}
          </ul>
        </>
      ) : null}
      {offering.map((step) => (
        <div key={`${step.nodeId}:${step.key}`}>
          <p className="small fw-semibold mt-2 mb-1">{step.name}</p>
          {step.note === undefined ? null : (
            <p className="small text-body-secondary mb-1">{step.note}</p>
          )}
          <ul className="list-unstyled d-grid gap-1 mb-0">
            {step.data.map((data) => {
              const reference = `${STEPS_ROOT}.${step.key}.${data.key}`;
              return (
                <ReferenceRow
                  key={reference}
                  reference={reference}
                  label={data.label}
                  copied={copied === reference}
                  onCopy={() => {
                    copy(reference);
                    onPick({
                      nodeId: step.nodeId,
                      stepKey: step.key,
                      dataKey: data.key,
                      fieldId: data.fieldId,
                    });
                  }}
                />
              );
            })}
          </ul>
        </div>
      ))}
      {fromCall ? (
        <p className="small text-body-secondary mt-2 mb-0">
          Quando outro processo chama este, <code>entrada.dado</code> lê o que a
          chamada mandou. Iniciado de outro jeito, o processo não tem essas
          entradas.
        </p>
      ) : null}
      {offering.length > 0 ? (
        <p className="small text-body-secondary mt-2 mb-0">
          Todo número é decimal: <code>string(dado)</code> escreve 3.0, e{' '}
          <code>string(int(dado))</code> escreve 3.
        </p>
      ) : null}
    </details>
  );
}
