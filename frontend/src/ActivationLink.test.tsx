import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ActivationLink } from './ActivationLink';

const LINK = `${window.location.origin}/ativar?token=tok-9`;

function renderLink() {
  render(<ActivationLink email="a@b.pt" token="tok-9" expiresAt="2026-12-10T10:00:00Z" />);
}

describe('ActivationLink', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the link and confirms the copy', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    renderLink();

    expect(screen.getByLabelText('Link de ativação')).toHaveValue(LINK);
    await userEvent.click(screen.getByRole('button', { name: 'Copiar' }));

    expect(writeText).toHaveBeenCalledWith(LINK);
    const confirmation = await screen.findByText('Link copiado.');
    expect(screen.getAllByRole('status')).toContain(confirmation);
  });

  it('URL-encodes the token in the link', () => {
    render(<ActivationLink email="a@b.pt" token="a+b/c=" expiresAt="2026-12-10T10:00:00Z" />);

    expect(screen.getByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=a%2Bb%2Fc%3D`,
    );
  });

  it('asks to copy by hand when the clipboard refuses', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('denied'));
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    renderLink();

    await userEvent.click(screen.getByRole('button', { name: 'Copiar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível copiar; copie o link à mão.',
    );
    expect(screen.queryByText('Link copiado.')).not.toBeInTheDocument();
  });

  it('has no Copiar button without a clipboard', () => {
    vi.stubGlobal('navigator', { ...navigator, clipboard: undefined });
    renderLink();

    expect(screen.getByLabelText('Link de ativação')).toHaveValue(LINK);
    expect(screen.queryByRole('button', { name: 'Copiar' })).not.toBeInTheDocument();
  });
});
