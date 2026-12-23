import { useId } from 'react';

import type { StepFieldReview } from '../model/step-field-review';
import { FormFieldCard } from './form-field-card';
import type { FormBuilder } from './use-form-builder';
import type { FormDrag } from './use-form-drag';

export interface FormFieldListProps {
  /** Nome da lista, que muda conforme o bloco. */
  readonly title: string;
  readonly reviews: readonly StepFieldReview[];
  readonly builder: FormBuilder;
  readonly drag: FormDrag;
  readonly readOnly: boolean;
}

function EmptyForm({
  readOnly,
}: Readonly<Pick<FormFieldListProps, 'readOnly'>>) {
  return (
    <div className="form-builder__empty">
      <p className="mb-0">
        Nenhum campo: a etapa é resolvida sem preencher nada.
      </p>
      {readOnly ? null : (
        <p className="small text-body-secondary mb-0">
          Arraste um tipo de campo para cá ou use o botão de incluir.
        </p>
      )}
    </div>
  );
}

/** O formulário em montagem: os campos na ordem em que a tarefa os mostra, e a área onde se solta o que é arrastado. */
export function FormFieldList({
  title,
  reviews,
  builder,
  drag,
  readOnly,
}: Readonly<FormFieldListProps>) {
  const headingId = useId();
  const dropArea = readOnly ? {} : drag.area;
  const receiving = drag.slot !== null;
  return (
    <section
      id={builder.areaId}
      className={
        receiving
          ? 'form-builder__form form-builder__form--receiving'
          : 'form-builder__form'
      }
      aria-labelledby={headingId}
      tabIndex={-1}
      {...dropArea}
    >
      <h3 id={headingId} className="h6 fw-semibold">
        {title}
      </h3>
      {reviews.length === 0 ? (
        <EmptyForm readOnly={readOnly} />
      ) : (
        <ol className="list-unstyled d-grid gap-2 mb-0">
          {reviews.map((review) => (
            <FormFieldCard
              key={review.field.id}
              review={review}
              builder={builder}
              drag={drag}
              readOnly={readOnly}
            />
          ))}
        </ol>
      )}
    </section>
  );
}
