import { useEffect, useId, useState } from 'react';
import { fetchPayments, fetchUses, type Payment, type Use } from './api';
import { formatDateTime, formatEuros } from './format';

type Load =
  | { status: 'loading' }
  | { status: 'error'; message: string }
  | { status: 'loaded'; uses: Use[]; payments: Payment[] };

const KIND: Record<Payment['kind'], string> = {
  USE: 'Utilização',
  FINE: 'Coima',
  LOSS: 'Coima por perda',
};

const PAYMENT_STATUS: Record<Payment['status'], string> = {
  PAID: 'Pago',
  DECLINED: 'Recusado',
  REFUNDED: 'Reembolsado',
  WAIVED: 'Perdoado',
};

/** The state of a use: in progress, or returned with the delay and the fine, if any (BR8). */
function describeUse(use: Use): string {
  if (use.active) {
    return 'Em curso';
  }
  const late = use.lateMinutes ?? 0;
  const fine = use.fineCents ?? 0;
  // US04: without signal nobody knows whether the scooter is back, so it is not said to be returned.
  const end = use.signalLost ? 'Terminada sem sinal' : 'Devolvida';
  if (fine > 0) {
    return `${end}, ${late} min de atraso, coima ${formatEuros(fine)}`;
  }
  if (late > 0) {
    return `${end}, ${late} min de atraso`;
  }
  return end;
}

/** US06 (UC4): the resident's uses and payments, most recent first. */
export function HistoryPage({ residentId }: { residentId: number }) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const usesHeading = useId();
  const paymentsHeading = useId();

  useEffect(() => {
    // Strict Mode runs effects twice in development: ignore the answer of the discarded run.
    let ignore = false;
    Promise.all([fetchUses(residentId), fetchPayments(residentId)])
      .then(([uses, payments]) => {
        if (!ignore) {
          setLoad({ status: 'loaded', uses, payments });
        }
      })
      .catch((e: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: e.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, [residentId]);

  if (load.status === 'loading') {
    return <p>A carregar o histórico…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar o histórico: {load.message}</p>;
  }

  const { uses, payments } = load;
  return (
    <>
      <h3 id={usesHeading}>Utilizações</h3>
      {uses.length === 0 ? (
        <p>Ainda não fez nenhuma utilização.</p>
      ) : (
        <table aria-labelledby={usesHeading}>
          <thead>
            <tr>
              <th scope="col">Início</th>
              <th scope="col">Trotinete</th>
              <th scope="col">Duração</th>
              <th scope="col">Pago</th>
              <th scope="col">Estado</th>
            </tr>
          </thead>
          <tbody>
            {uses.map((use) => (
              <tr key={use.id}>
                <td>{formatDateTime(use.startedAt)}</td>
                <td>{use.scooterCode}</td>
                <td>{use.durationMinutes} min</td>
                <td>{formatEuros(use.amountPaidCents)}</td>
                <td>{describeUse(use)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
      <h3 id={paymentsHeading}>Pagamentos</h3>
      {payments.length === 0 ? (
        <p>Ainda não tem pagamentos.</p>
      ) : (
        <table aria-labelledby={paymentsHeading}>
          <thead>
            <tr>
              <th scope="col">Data</th>
              <th scope="col">Tipo</th>
              <th scope="col">Trotinete</th>
              <th scope="col">Valor</th>
              <th scope="col">Estado</th>
            </tr>
          </thead>
          <tbody>
            {payments.map((payment) => (
              <tr key={payment.id}>
                <td>{formatDateTime(payment.createdAt)}</td>
                <td>{KIND[payment.kind]}</td>
                <td>{payment.scooterCode}</td>
                <td>{formatEuros(payment.amountCents)}</td>
                <td>{PAYMENT_STATUS[payment.status]}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </>
  );
}
