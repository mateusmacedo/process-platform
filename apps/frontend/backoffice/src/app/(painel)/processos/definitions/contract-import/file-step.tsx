'use client';

import { CFormCheck, CFormInput } from '@coreui/react';
import { type ChangeEvent, useId } from 'react';

import type { ContractKind } from '@/shared/api/contract-reading-contract';

interface KindChoice {
  readonly kind: ContractKind;
  readonly label: string;
  readonly fileLabel: string;
  readonly accept: string;
  readonly formats: string;
}

const KIND_CHOICES: Readonly<Record<ContractKind, KindChoice>> = {
  contract: {
    kind: 'contract',
    label: 'Contrato de serviço',
    fileLabel: 'Arquivo do contrato',
    accept:
      '.json,.yaml,.yml,.wsdl,.xml,application/json,application/yaml,application/xml,text/xml',
    formats:
      'Formatos aceitos: OpenAPI 3.0 e 3.1 (JSON ou YAML), Swagger 2.0 (JSON ou YAML), WSDL 1.1 (XML) e coleção do Postman 2.x (JSON). Até 2 MiB.',
  },
  'json-example': {
    kind: 'json-example',
    label: 'Exemplo de JSON',
    fileLabel: 'Arquivo do exemplo',
    accept: '.json,application/json',
    formats: 'Formato aceito: um objeto JSON com campos. Até 2 MiB.',
  },
};

export interface FileStepProps {
  readonly kind: ContractKind;
  /** Na reimportação, o que se importa já está decidido. */
  readonly fixedKind: boolean;
  readonly onKind: (kind: ContractKind) => void;
  readonly onFile: (file: File) => void;
}

/** O que se importa e o arquivo; escolher o arquivo já o envia. */
export function FileStep({
  kind,
  fixedKind,
  onKind,
  onFile,
}: Readonly<FileStepProps>) {
  const id = useId();
  const chosen = KIND_CHOICES[kind];

  function choose(event: ChangeEvent<HTMLInputElement>) {
    const input = event.currentTarget;
    const file = input.files?.[0];
    input.value = '';
    if (file) {
      onFile(file);
    }
  }

  return (
    <>
      {fixedKind ? null : (
        <fieldset className="mb-3">
          <legend className="fs-6">O que você vai importar</legend>
          {Object.values(KIND_CHOICES).map((choice) => (
            <CFormCheck
              inline
              key={choice.kind}
              type="radio"
              id={`${id}-${choice.kind}`}
              name={`${id}-kind`}
              label={choice.label}
              checked={kind === choice.kind}
              onChange={() => onKind(choice.kind)}
            />
          ))}
        </fieldset>
      )}
      <CFormInput
        id={`${id}-file`}
        type="file"
        accept={chosen.accept}
        label={chosen.fileLabel}
        aria-describedby={`${id}-formats`}
        onChange={choose}
      />
      <p id={`${id}-formats`} className="form-text">
        {chosen.formats}
      </p>
    </>
  );
}
