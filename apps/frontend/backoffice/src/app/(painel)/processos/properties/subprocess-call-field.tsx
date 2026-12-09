import { CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  type CallableSource,
  useCallableProcesses,
} from '../callable-processes';
import type { CalledProcess } from '../model/blocks';
import { callPatch } from '../model/subprocess-call';
import type { ProcessNode } from '../process-graph';
import type { PanelCommands } from './panel-commands';

/** Valor do desenho embutido no seletor; as versões chamadas usam `<processo>:<versão>`. */
const EMBEDDED = '';

interface OfferedParams {
  readonly callable: CallableSource;
  readonly called: CalledProcess;
}

/** A versão chamada continua na lista; ficou de fora quando foi desativada ou o processo foi arquivado. */
function isOffered({ callable, called }: Readonly<OfferedParams>): boolean {
  return callable.processes.some(
    (item) =>
      item.definitionId === called.definitionId &&
      item.versions.includes(called.version),
  );
}

export interface SubprocessCallFieldProps {
  readonly node: ProcessNode;
  readonly commands: Pick<PanelCommands, 'updateBlock'>;
}

/**
 * De onde vem o desenho do subprocesso: desenhado aqui ou copiado de uma versão publicada de outro processo. A cópia
 * fica congelada; editar o desenho de dentro desliga a chamada.
 */
export function SubprocessCallField({
  node,
  commands,
}: Readonly<SubprocessCallFieldProps>) {
  const id = useId();
  const callable = useCallableProcesses();
  const [error, setError] = useState('');
  const [reading, setReading] = useState(false);
  const { called } = node.data;
  const value = called ? `${called.definitionId}:${called.version}` : EMBEDDED;

  async function choose(next: string) {
    setError('');
    if (next === EMBEDDED) {
      commands.updateBlock({ nodeId: node.id, patch: { called: undefined } });
      return;
    }
    const separator = next.lastIndexOf(':');
    const definitionId = next.slice(0, separator);
    const version = Number(next.slice(separator + 1));
    const process = callable.processes.find(
      (item) => item.definitionId === definitionId,
    );
    if (process === undefined) {
      return;
    }
    setReading(true);
    const loaded = await callable.readVersion({ definitionId, version });
    setReading(false);
    if (loaded.kind === 'failed') {
      setError(loaded.message);
      return;
    }
    const result = callPatch({
      called: { definitionId, name: process.name, version },
      documentText: loaded.documentText,
    });
    if (!result.ok) {
      setError(result.message);
      return;
    }
    commands.updateBlock({ nodeId: node.id, patch: result.patch });
  }

  const help = called
    ? `Cópia da versão ${called.version} de ${called.name}. Editar o desenho de dentro desliga a chamada.`
    : 'Desenhado aqui, em "Abrir subprocesso".';

  return (
    <CFormSelect
      id={id}
      label="Desenho do subprocesso"
      value={value}
      text={help}
      disabled={reading}
      invalid={error !== ''}
      feedbackInvalid={error}
      onChange={(event) => {
        void choose(event.target.value);
      }}
    >
      <option value={EMBEDDED}>Desenhado aqui</option>
      {called && !isOffered({ callable, called }) ? (
        <option
          value={value}
        >{`${called.name}, versão ${called.version}`}</option>
      ) : null}
      {callable.processes.map((process) => (
        <optgroup key={process.definitionId} label={process.name}>
          {[...process.versions]
            .sort((a, b) => b - a)
            .map((version) => (
              <option
                key={version}
                value={`${process.definitionId}:${version}`}
              >
                {`${process.name}, versão ${version}`}
              </option>
            ))}
        </optgroup>
      ))}
    </CFormSelect>
  );
}
