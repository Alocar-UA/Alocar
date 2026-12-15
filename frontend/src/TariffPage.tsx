import { useEffect, useState, type FormEvent } from 'react';
import { defineFranchiseTariff, fetchFranchiseTariff, type FranchiseTariff } from './api';
import { formatEuros } from './format';

/** The highest rate the server accepts, in cents (Franchise.MAX_RATE_CENTS, 100 €). */
const MAX_CENTS = 10_000;

/** A whole number of cents from 0 to MAX_CENTS, or null. */
function centsOf(text: string): number | null {
  if (!/^\d+$/.test(text.trim())) {
    return null;
  }
  const cents = Number(text);
  return cents <= MAX_CENTS ? cents : null;
}

type Feedback = { kind: 'saved' | 'error'; message: string };

/** US14 (UC8): the franchisee sees and sets the rate per minute and the late fine of their city. */
export function TariffPage({ franchiseId }: { franchiseId: number }) {
  const [inForce, setInForce] = useState<FranchiseTariff | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [rate, setRate] = useState('');
  const [fine, setFine] = useState('');
  const [saving, setSaving] = useState(false);
  const [feedback, setFeedback] = useState<Feedback | null>(null);

  useEffect(() => {
    let current = true;
    fetchFranchiseTariff(franchiseId)
      .then((tariff) => {
        if (current) {
          setInForce(tariff);
          setRate(String(tariff.ratePerMinuteCents));
          setFine(String(tariff.finePerLateMinuteCents));
        }
      })
      .catch((e: Error) => current && setLoadError(e.message));
    return () => {
      current = false;
    };
  }, [franchiseId]);

  if (loadError) {
    return <p role="alert">Não foi possível carregar a tarifa: {loadError}</p>;
  }
  if (inForce === null) {
    return null;
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    const ratePerMinuteCents = centsOf(rate);
    const finePerLateMinuteCents = centsOf(fine);
    if (ratePerMinuteCents === null || finePerLateMinuteCents === null) {
      setFeedback({
        kind: 'error',
        message: `indique um número inteiro de cêntimos entre 0 e ${MAX_CENTS} (100 €).`,
      });
      return;
    }
    setSaving(true);
    setFeedback(null);
    try {
      const saved = await defineFranchiseTariff(franchiseId, {
        ratePerMinuteCents,
        finePerLateMinuteCents,
      });
      setInForce(saved);
      setFeedback({
        kind: 'saved',
        message:
          `Tarifa guardada: ${formatEuros(saved.ratePerMinuteCents)} por minuto; ` +
          `coima de ${formatEuros(saved.finePerLateMinuteCents)} por minuto de atraso. ` +
          'As utilizações já começadas mantêm a tarifa que tinham.',
      });
    } catch (error) {
      setFeedback({ kind: 'error', message: (error as Error).message });
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={save} noValidate>
      <p>
        Em vigor: {formatEuros(inForce.ratePerMinuteCents)} por minuto; coima de{' '}
        {formatEuros(inForce.finePerLateMinuteCents)} por minuto a partir de 10 min de atraso.
      </p>
      <p>
        <label htmlFor="rate">Tarifa por minuto (cêntimos)</label>{' '}
        <input
          id="rate"
          type="number"
          min={0}
          max={MAX_CENTS}
          step={1}
          value={rate}
          onChange={(e) => setRate(e.target.value)}
        />
      </p>
      <p>
        <label htmlFor="fine">Coima por minuto de atraso (cêntimos)</label>{' '}
        <input
          id="fine"
          type="number"
          min={0}
          max={MAX_CENTS}
          step={1}
          value={fine}
          onChange={(e) => setFine(e.target.value)}
        />
      </p>
      <p>
        <small>
          A tarifa e a coima aplicam-se às utilizações que começarem a partir de agora, em todos os
          hubs da franquia. O residente paga a tarifa ao levantar a trotinete; a coima só se aplica
          a partir de 10 minutos de atraso.
        </small>
      </p>

      <button type="submit" disabled={saving}>
        Guardar tarifa
      </button>

      {feedback?.kind === 'saved' && <p role="status">{feedback.message}</p>}
      {feedback?.kind === 'error' && (
        <p role="alert">Não foi possível guardar a tarifa: {feedback.message}</p>
      )}
    </form>
  );
}
