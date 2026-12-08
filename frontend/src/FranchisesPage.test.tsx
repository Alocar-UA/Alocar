import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { FranchisesPage } from './FranchisesPage';

const fetchMock = vi.fn();

function json(status: number, body: unknown) {
  return { ok: status < 400, status, json: () => Promise.resolve(body) };
}

async function register() {
  await userEvent.type(await screen.findByLabelText('Cidade'), 'Braga');
  await userEvent.type(screen.getByLabelText('Email do titular'), 'titular@braga.pt');
  await userEvent.click(screen.getByRole('button', { name: 'Registar' }));
}

describe('FranchisesPage', () => {
  beforeEach(() => {
    sessionStorage.clear();
    fetchMock.mockReset();
    vi.stubGlobal('fetch', fetchMock);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists the franchises', async () => {
    fetchMock.mockResolvedValue(
      json(200, [
        { id: 1, city: 'Aveiro' },
        { id: 2, city: 'Porto' },
      ]),
    );
    render(<FranchisesPage />);

    const list = await screen.findByRole('list', { name: 'Franquias' });
    expect(list).toHaveTextContent('Aveiro');
    expect(list).toHaveTextContent('Porto');
  });

  it('says when there are no franchises', async () => {
    fetchMock.mockResolvedValue(json(200, []));
    render(<FranchisesPage />);

    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
  });

  it('registers a franchise and shows the holder activation link', async () => {
    fetchMock.mockImplementation((_url: string, init?: RequestInit) => {
      if (init?.method === 'POST') {
        return Promise.resolve(
          json(201, {
            franchiseId: 3,
            city: 'Braga',
            holderEmail: 'titular@braga.pt',
            activationToken: 'tok-2',
            activationExpiresAt: '2026-12-10T10:00:00Z',
          }),
        );
      }
      const braga = fetchMock.mock.calls.some(([, i]) => i?.method === 'POST');
      return Promise.resolve(
        json(
          200,
          braga
            ? [
                { id: 1, city: 'Aveiro' },
                { id: 3, city: 'Braga' },
              ]
            : [{ id: 1, city: 'Aveiro' }],
        ),
      );
    });
    render(<FranchisesPage />);

    await register();

    expect(await screen.findByLabelText('Link de ativação')).toHaveValue(
      `${window.location.origin}/ativar?token=tok-2`,
    );
    expect(await screen.findByText('Braga')).toBeInTheDocument();
    const post = fetchMock.mock.calls.find(([, i]) => i?.method === 'POST')!;
    expect(post[0]).toBe('/api/v1/franchises');
    expect(JSON.parse(post[1].body)).toEqual({ city: 'Braga', holderEmail: 'titular@braga.pt' });
  });

  it('shows the server message when the city is taken', async () => {
    fetchMock.mockImplementation((_url: string, init?: RequestInit) =>
      Promise.resolve(
        init?.method === 'POST'
          ? json(409, { status: 409, detail: 'Já existe uma franquia nesta cidade' })
          : json(200, [{ id: 1, city: 'Braga' }]),
      ),
    );
    render(<FranchisesPage />);

    await register();

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'Já existe uma franquia nesta cidade',
    );
    expect(screen.queryByLabelText('Link de ativação')).not.toBeInTheDocument();
  });

  it('disables Registar while the request is pending and sends it once', async () => {
    fetchMock.mockImplementation((_url: string, init?: RequestInit) =>
      init?.method === 'POST' ? new Promise(() => {}) : Promise.resolve(json(200, [])),
    );
    render(<FranchisesPage />);
    await userEvent.type(await screen.findByLabelText('Cidade'), 'Braga');
    await userEvent.type(screen.getByLabelText('Email do titular'), 'titular@braga.pt');
    const button = screen.getByRole('button', { name: 'Registar' });

    await userEvent.dblClick(button);

    expect(button).toBeDisabled();
    expect(fetchMock.mock.calls.filter(([, i]) => i?.method === 'POST')).toHaveLength(1);
  });
});
