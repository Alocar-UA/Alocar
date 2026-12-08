import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import App from './App';

function renderAt(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

describe('App', () => {
  beforeEach(() => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue({ ok: true, json: () => Promise.resolve([]) }),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('shows the hubs on the home page', async () => {
    renderAt('/');

    expect(screen.getByRole('heading', { name: 'Hubs' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem hubs registados.')).toBeInTheDocument();
  });

  it("shows the manager's hub hours page (US09)", async () => {
    renderAt('/gestor/horario');

    expect(screen.getByRole('heading', { name: 'Horário do hub' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem hubs registados.')).toBeInTheDocument();
  });

  it("shows the franchisee's fleet page (US11)", async () => {
    renderAt('/franqueado/frota');

    expect(screen.getByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
  });

  it("shows the franchisee's indicators page (US15)", async () => {
    renderAt('/franqueado/indicadores');

    expect(screen.getByRole('heading', { name: 'Indicadores da franquia' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: 'Frota' }));
    expect(screen.getByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();
    await userEvent.click(screen.getByRole('link', { name: 'Indicadores' }));
    expect(screen.getByRole('heading', { name: 'Indicadores da franquia' })).toBeInTheDocument();
  });

  it("shows the franchisee's maintenance page (US13)", async () => {
    renderAt('/franqueado/manutencao');

    expect(screen.getByRole('heading', { name: 'Tickets de manutenção' })).toBeInTheDocument();
    expect(await screen.findByText('Ainda não existem franquias.')).toBeInTheDocument();
  });

  it('navigates between the pages', async () => {
    renderAt('/');

    await userEvent.click(screen.getByRole('link', { name: 'Horário do hub' }));
    expect(screen.getByRole('heading', { name: 'Horário do hub' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: 'Frota' }));
    expect(screen.getByRole('heading', { name: 'Frota da franquia' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: 'Manutenção' }));
    expect(screen.getByRole('heading', { name: 'Tickets de manutenção' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('link', { name: 'Hubs' }));
    expect(screen.getByRole('heading', { name: 'Hubs' })).toBeInTheDocument();
  });
});
