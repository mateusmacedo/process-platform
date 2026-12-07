import { render, screen } from '@testing-library/react';

import { AttachmentsSection } from './attachments-section';

describe('AttachmentsSection', () => {
  it('fora do quadro do serviço, oferece anexar e não tem lista para ler', () => {
    render(
      <AttachmentsSection
        card={{ id: 'a', title: 'Contrato' }}
        commands={{ addAttachment: vi.fn(), removeAttachment: vi.fn() }}
      />,
    );

    expect(screen.getByLabelText('Anexar arquivo')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Carregar mais anexos' }),
    ).toBeNull();
  });
});
