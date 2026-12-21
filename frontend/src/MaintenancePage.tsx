import { useEffect, useState } from 'react';
import {
  closeMaintenanceTicket,
  fetchMaintenanceTickets,
  fetchSubfleetMaintenanceTickets,
  type MaintenanceTicket,
} from './api';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; tickets: MaintenanceTicket[]; loadedAt: number };

type Feedback = { kind: 'done'; message: string } | { kind: 'error'; message: string } | null;

/** The franchisee's franchise (reads and closes) or the manager's residence (reads only, BR12). */
type Scope =
  { franchiseId: number; subfleetId?: never } | { subfleetId: number; franchiseId?: never };

const formatDate = (iso: string) => new Date(iso).toLocaleString('pt-PT');

/**
 * US13 (UC9): the franchisee follows the open maintenance tickets of the franchise and closes each
 * one once the scooter is repaired, which makes it available again (BR11), or once a lost scooter will
 * not come back. The manager of a
 * residence follows the tickets of its scooters, without closing them (BR12).
 */
export function MaintenancePage({ franchiseId, subfleetId }: Scope) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [closing, setClosing] = useState<number | null>(null);
  const [feedback, setFeedback] = useState<Feedback>(null);
  const canClose = franchiseId !== undefined;

  useEffect(() => {
    let ignore = false;
    const tickets =
      franchiseId !== undefined
        ? fetchMaintenanceTickets(franchiseId)
        : fetchSubfleetMaintenanceTickets(subfleetId!);
    tickets
      .then((loaded) => {
        // When the tickets were loaded: a deadline before it is shown as missed.
        if (!ignore) setLoad({ status: 'loaded', tickets: loaded, loadedAt: Date.now() });
      })
      .catch((error: Error) => {
        if (!ignore) setLoad({ status: 'error', message: error.message });
      });
    return () => {
      ignore = true;
    };
  }, [franchiseId, subfleetId]);

  if (load.status === 'loading') {
    return <p>A carregar tickets…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar os tickets: {load.message}</p>;
  }

  async function close(ticket: MaintenanceTicket) {
    setFeedback(null);
    setClosing(ticket.id);
    try {
      const closed = await closeMaintenanceTicket(ticket.id);
      setLoad((current) =>
        current.status === 'loaded'
          ? { ...current, tickets: current.tickets.filter((t) => t.id !== ticket.id) }
          : current,
      );
      setFeedback({
        kind: 'done',
        message: `Ticket fechado: a ${ticket.scooterCode} ${
          closed.scooterStatus === 'RETIRED' ? 'continua retirada da frota' : 'está disponível'
        }`,
      });
    } catch (error) {
      setFeedback({
        kind: 'error',
        message: `Não foi possível fechar o ticket: ${(error as Error).message}`,
      });
    } finally {
      setClosing(null);
    }
  }

  const { tickets, loadedAt } = load;
  return (
    <>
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
              {canClose && <th scope="col">Reparação</th>}
            </tr>
          </thead>
          <tbody>
            {tickets.map((ticket) => (
              <tr key={ticket.id}>
                <td>
                  {ticket.scooterCode}
                  {ticket.scooterStatus === 'RETIRED' && ' (retirada da frota)'}
                </td>
                <td>{ticket.hubName}</td>
                <td>{ticket.description}</td>
                <td>{formatDate(ticket.openedAt)}</td>
                <td>
                  {formatDate(ticket.deadline)}
                  {Date.parse(ticket.deadline) < loadedAt && <strong> (prazo ultrapassado)</strong>}
                </td>
                {canClose && (
                  <td>
                    <button type="button" disabled={closing !== null} onClick={() => close(ticket)}>
                      Fechar ticket
                    </button>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <p>
        <small>
          {canClose
            ? 'Fechar o ticket depois da reparação volta a pôr a trotinete disponível; enquanto está aberto, a trotinete não pode ser levantada. Uma trotinete perdida continua retirada da frota depois de fechar o ticket; se ainda puder voltar, deixe-o aberto, para ela ser reparada primeiro.'
            : 'Enquanto o ticket está aberto, a trotinete não pode ser levantada; o franqueado fecha-o depois da reparação.'}
        </small>
      </p>
    </>
  );
}
