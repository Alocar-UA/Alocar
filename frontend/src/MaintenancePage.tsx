import { useCallback, useEffect, useState } from 'react';
import {
  closeMaintenanceTicket,
  fetchFranchises,
  fetchMaintenanceTickets,
  type Franchise,
  type MaintenanceTicket,
} from './api';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; franchises: Franchise[] };

type Feedback = { kind: 'done'; message: string } | { kind: 'error'; message: string } | null;

const formatDate = (iso: string) => new Date(iso).toLocaleString('pt-PT');

/**
 * US13 (UC9): the franchisee follows the open maintenance tickets of the franchise and closes each
 * one once the scooter is repaired, which makes it available again (BR11).
 */
export function MaintenancePage() {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [franchiseId, setFranchiseId] = useState<number | null>(null);
  const [tickets, setTickets] = useState<MaintenanceTicket[]>([]);
  // When the tickets were loaded: a deadline before it is shown as missed.
  const [loadedAt, setLoadedAt] = useState(0);
  const [closing, setClosing] = useState<number | null>(null);
  const [feedback, setFeedback] = useState<Feedback>(null);

  const showError = (action: string) => (error: Error) =>
    setFeedback({ kind: 'error', message: `Não foi possível ${action}: ${error.message}` });

  const chooseFranchise = useCallback(async (id: number) => {
    setFranchiseId(id);
    setTickets(await fetchMaintenanceTickets(id));
    setLoadedAt(Date.now());
  }, []);

  useEffect(() => {
    fetchFranchises()
      .then(async (franchises) => {
        setLoad({ status: 'loaded', franchises });
        if (franchises.length > 0) {
          await chooseFranchise(franchises[0].id);
        }
      })
      .catch((error: Error) => setLoad({ status: 'error', message: error.message }));
  }, [chooseFranchise]);

  if (load.status === 'loading') {
    return <p>A carregar franquias…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar as franquias: {load.message}</p>;
  }
  if (load.franchises.length === 0 || franchiseId === null) {
    return <p>Ainda não existem franquias.</p>;
  }

  async function close(ticket: MaintenanceTicket) {
    setFeedback(null);
    setClosing(ticket.id);
    try {
      await closeMaintenanceTicket(ticket.id);
      setTickets((current) => current.filter((t) => t.id !== ticket.id));
      setFeedback({
        kind: 'done',
        message: `Ticket fechado: a ${ticket.scooterCode} está disponível`,
      });
    } catch (error) {
      showError('fechar o ticket')(error as Error);
    } finally {
      setClosing(null);
    }
  }

  return (
    <>
      <p>
        <label htmlFor="franchise">Franquia</label>{' '}
        <select
          id="franchise"
          value={franchiseId}
          onChange={(e) => {
            setFeedback(null);
            chooseFranchise(Number(e.target.value)).catch(showError('carregar os tickets'));
          }}
        >
          {load.franchises.map((franchise) => (
            <option key={franchise.id} value={franchise.id}>
              {franchise.city}
            </option>
          ))}
        </select>
      </p>

      {feedback?.kind === 'done' && <p role="status">{feedback.message}</p>}
      {feedback?.kind === 'error' && <p role="alert">{feedback.message}</p>}

      {tickets.length === 0 ? (
        <p>Não há tickets de manutenção abertos.</p>
      ) : (
        <table aria-label="Tickets de manutenção abertos">
          <thead>
            <tr>
              <th scope="col">Trotinete</th>
              <th scope="col">Hub</th>
              <th scope="col">Avaria</th>
              <th scope="col">Aberto em</th>
              <th scope="col">Prazo</th>
              <th scope="col">Reparação</th>
            </tr>
          </thead>
          <tbody>
            {tickets.map((ticket) => (
              <tr key={ticket.id}>
                <td>{ticket.scooterCode}</td>
                <td>{ticket.hubName}</td>
                <td>{ticket.description}</td>
                <td>{formatDate(ticket.openedAt)}</td>
                <td>
                  {formatDate(ticket.deadline)}
                  {Date.parse(ticket.deadline) < loadedAt && <strong> (prazo ultrapassado)</strong>}
                </td>
                <td>
                  <button type="button" disabled={closing !== null} onClick={() => close(ticket)}>
                    Fechar ticket
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p>
        <small>
          Fechar o ticket depois da reparação volta a pôr a trotinete disponível; enquanto está
          aberto, a trotinete não pode ser levantada.
        </small>
      </p>
    </>
  );
}
