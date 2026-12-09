import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { JoinLinkPage } from './JoinLinkPage';

const fetchMock = vi.fn();
const LINK = `${window.location.origin}/aderir?token=tok-7`;

function reply(status: number, body?: unknown) {
  return {
    ok: status >= 200 && status < 300,
    status,
    json: () => (body === undefined ? Promise.reject(new Error('no body')) : Promise.resolve(body)),
  };
}

function residence(joinLinkActive: boolean, joinToken: string | null = 'tok-7') {
  return {
    id: 7,
    franchiseId: 1,
    name: 'Residência Ria Nova',
    joinLinkActive,
    ...(joinToken !== null && { joinToken }),
  };
}

describe('JoinLinkPage (US08)', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the join link of the residence to share with the residents', async () => {
    fetchMock.mockResolvedValue(reply(200, residence(true)));
    render(<JoinLinkPage subfleetId={7} />);

    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(LINK);
    expect(
      screen.getByText(
        'Partilhe este link com os residentes da Residência Ria Nova. Quem o abrir cria a sua conta nesta residência.',
      ),
    ).toBeInTheDocument();
    expect(fetchMock).toHaveBeenCalledTimes(1);
    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/subfleets/7');
  });

  it('URL-encodes the token in the link', async () => {
    fetchMock.mockResolvedValue(reply(200, residence(true, 'a+b/c=')));
    render(<JoinLinkPage subfleetId={7} />);

    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(
      `${window.location.origin}/aderir?token=a%2Bb%2Fc%3D`,
    );
  });

  it('copies the link and confirms it', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    fetchMock.mockResolvedValue(reply(200, residence(true)));
    render(<JoinLinkPage subfleetId={7} />);

    await userEvent.click(await screen.findByRole('button', { name: 'Copiar' }));

    expect(writeText).toHaveBeenCalledWith(LINK);
    expect(await screen.findByRole('status')).toHaveTextContent('Link copiado.');
  });

  it('asks to copy by hand when the clipboard refuses', async () => {
    const writeText = vi.fn().mockRejectedValue(new Error('denied'));
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    fetchMock.mockResolvedValue(reply(200, residence(true)));
    render(<JoinLinkPage subfleetId={7} />);

    await userEvent.click(await screen.findByRole('button', { name: 'Copiar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível copiar; copie o link à mão.',
    );
    expect(screen.queryByText('Link copiado.')).not.toBeInTheDocument();
  });

  it('has no Copiar button without a clipboard', async () => {
    vi.stubGlobal('navigator', { ...navigator, clipboard: undefined });
    fetchMock.mockResolvedValue(reply(200, residence(true)));
    render(<JoinLinkPage subfleetId={7} />);

    expect(await screen.findByLabelText('Link de adesão')).toHaveValue(LINK);
    expect(screen.queryByRole('button', { name: 'Copiar' })).not.toBeInTheDocument();
  });

  it('says the link is disabled and shows no link to share', async () => {
    fetchMock.mockResolvedValue(reply(200, residence(false, null)));
    render(<JoinLinkPage subfleetId={7} />);

    expect(
      await screen.findByText(
        'O link de adesão da Residência Ria Nova está desativado. Peça um link novo ao franqueado.',
      ),
    ).toBeInTheDocument();
    expect(screen.queryByLabelText('Link de adesão')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Copiar' })).not.toBeInTheDocument();
  });

  it('shows why the link could not be loaded', async () => {
    fetchMock.mockResolvedValue(reply(403, { detail: 'Acesso recusado' }));
    render(<JoinLinkPage subfleetId={7} />);

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Não foi possível carregar o link de adesão: Sem permissão',
    );
    expect(screen.queryByLabelText('Link de adesão')).not.toBeInTheDocument();
  });
});
