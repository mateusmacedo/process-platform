import { fireEvent, render, screen } from '@testing-library/react';

import { NO_SAMPLE_EXTRAS, type SampleExtras } from './automation-test-sample';
import { SampleExtrasFields } from './automation-test-sample-fields';

const FIELD_CASES: readonly (readonly [string, keyof SampleExtras, string])[] =
  [
    ['Título do cartão', 'title', 'Pedido 12'],
    ['Irmãos, com o próprio cartão', 'siblingsTotal', '4'],
    ['Irmãos concluídos', 'siblingsDone', '2'],
    ['Instante do evento (agenda)', 'instant', '2026-12-17T12:00:00Z'],
    ['Causa do encerramento', 'cause', 'completed'],
  ];

describe('SampleExtrasFields', () => {
  it('mostra os cinco campos opcionais sob a legenda do exemplo', () => {
    render(
      <SampleExtrasFields
        onChange={() => undefined}
        values={NO_SAMPLE_EXTRAS}
      />,
    );

    expect(
      screen.getByRole('group', { name: 'Campos opcionais do exemplo' }),
    ).toBeTruthy();
    for (const [label] of FIELD_CASES) {
      expect(screen.getByLabelText(label)).toBeTruthy();
    }
  });

  it.each(FIELD_CASES)(
    'avisa a mudança do campo "%s" com o valor digitado',
    (label, field, value) => {
      const onChange = vi.fn();
      render(
        <SampleExtrasFields onChange={onChange} values={NO_SAMPLE_EXTRAS} />,
      );

      fireEvent.change(screen.getByLabelText(label), {
        target: { value },
      });

      expect(onChange).toHaveBeenCalledWith({
        ...NO_SAMPLE_EXTRAS,
        [field]: value,
      });
    },
  );
});
