import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { InviteManager } from './InviteManager';

const SUBFLEETS = [
  { id: 10, franchiseId: 1, name: 'Residência Ria Nova' },
  { id: 11, franchiseId: 1, name: 'Condomínio Jardim do Rio' },
];

const fetchMock = vi.fn();

function reply(status: number, body: unknown) {
  fetchMock.mockResolvedValue({ ok: status < 400, status, json: () => Promise.resolve(body) });
}

async function invite() {
  await userEvent.selectOptions(
    screen.getByLabelText('Subfrota do gestor'),
    'Condomínio Jardim do Rio',
  );
  await userEvent.type(screen.getByLabelText('Email do gestor'), 'novo@alocar.demo');
  await userEvent.click(screen.getByRole('button', { name: 'Convidar' }));
}

describe('InviteManager', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('invites a manager and shows the activation link', async () => {
    reply(201, {
      accountId: 5,
      email: 'novo@alocar.demo',
      role: 'MANAGER',
      activationToken: 'tok-1',
      activationExpiresAt: '2026-12-10T10:00:00Z',
    });
    render(<InviteManager subfleets={SUBFLEETS} />);

    await invite();

    expect(await screen.findByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-1`,
    );
    expect(screen.getByLabelText('Link de ativação')).toHaveAttribute('readonly');
    expect(screen.getByRole('status')).toHaveTextContent('Envie este link a novo@alocar.demo.');
    expect(screen.getByRole('status')).toHaveTextContent(
      `É válido até ${new Date('2026-12-10T10:00:00Z').toLocaleString('pt-PT')}.`,
    );
    const [url, init] = fetchMock.mock.calls[0];
    expect(url).toBe('/api/v1/subfleets/11/manager');
    expect(JSON.parse(init.body)).toEqual({ email: 'novo@alocar.demo' });
  });

  it('shows the server message on conflict', async () => {
    reply(409, { status: 409, detail: 'A subfrota já tem um gestor' });
    render(<InviteManager subfleets={SUBFLEETS} />);

    await invite();

    expect(await screen.findByRole('alert')).toHaveTextContent('A subfrota já tem um gestor');
    expect(screen.queryByLabelText('Link de ativação')).not.toBeInTheDocument();
  });

  it('keeps the last link, which is still valid, when the next invitation is refused', async () => {
    reply(201, {
      accountId: 5,
      email: 'novo@alocar.demo',
      role: 'MANAGER',
      activationToken: 'tok-1',
      activationExpiresAt: '2026-12-10T10:00:00Z',
    });
    render(<InviteManager subfleets={SUBFLEETS} />);
    await invite();
    await screen.findByLabelText('Link de ativação');

    reply(409, { status: 409, detail: 'A subfrota já tem um gestor' });
    await invite();

    expect(await screen.findByRole('alert')).toHaveTextContent('A subfrota já tem um gestor');
    expect(screen.getByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-1`,
    );
  });

  it('a new link is not shown as copied because the one before it was', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    const invitation = {
      accountId: 5,
      email: 'novo@alocar.demo',
      role: 'MANAGER',
      activationExpiresAt: '2026-12-10T10:00:00Z',
    };
    reply(201, { ...invitation, activationToken: 'tok-1' });
    render(<InviteManager subfleets={SUBFLEETS} />);
    await invite();
    await userEvent.click(await screen.findByRole('button', { name: 'Copiar' }));
    expect(await screen.findByText(/copiado/i)).toBeInTheDocument();

    reply(201, { ...invitation, activationToken: 'tok-2' });
    await invite();

    await waitFor(() =>
      expect(screen.getByLabelText('Link de ativação')).toHaveValue(
        `${window.location.origin}/ativar?token=tok-2`,
      ),
    );
    expect(screen.queryByText(/copiado/i)).not.toBeInTheDocument();
  });

  it('copies the link', async () => {
    const writeText = vi.fn().mockResolvedValue(undefined);
    vi.stubGlobal('navigator', { ...navigator, clipboard: { writeText } });
    reply(201, {
      accountId: 5,
      email: 'novo@alocar.demo',
      role: 'MANAGER',
      activationToken: 'tok-1',
      activationExpiresAt: '2026-12-10T10:00:00Z',
    });
    render(<InviteManager subfleets={SUBFLEETS} />);

    await invite();
    await userEvent.click(await screen.findByRole('button', { name: 'Copiar' }));

    expect(writeText).toHaveBeenCalledWith(`${window.location.origin}/ativar?token=tok-1`);
  });

  it('disables Convidar while the request is pending and sends it once', async () => {
    fetchMock.mockReturnValue(new Promise(() => {}));
    render(<InviteManager subfleets={SUBFLEETS} />);
    await userEvent.type(screen.getByLabelText('Email do gestor'), 'novo@alocar.demo');
    const button = screen.getByRole('button', { name: 'Convidar' });

    await userEvent.dblClick(button);

    expect(button).toBeDisabled();
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});
