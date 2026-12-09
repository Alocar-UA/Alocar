import { useEffect, useState, type FormEvent } from 'react';
import { fetchHubs, updateOpeningHours, type DayOfWeek, type Hub } from './api';
import { DAYS, describeSchedule, isAlwaysOpen } from './schedule';

interface Form {
  openDays: DayOfWeek[];
  allDay: boolean;
  openingTime: string;
  closingTime: string;
}

type Load =
  { status: 'loading' } | { status: 'error'; message: string } | { status: 'loaded'; hubs: Hub[] };

type Feedback = { kind: 'saved'; message: string } | { kind: 'error'; message: string } | null;

function formFor(hub: Hub): Form {
  return {
    openDays: [...hub.openDays],
    allDay: hub.openingTime === null,
    openingTime: hub.openingTime?.slice(0, 5) ?? '',
    closingTime: hub.closingTime?.slice(0, 5) ?? '',
  };
}

/** US09: the residence manager sets the days and hours the hub opens. */
export function HubHoursPage() {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const [hubId, setHubId] = useState<number | null>(null);
  const [form, setForm] = useState<Form | null>(null);
  const [feedback, setFeedback] = useState<Feedback>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    // A stale response (e.g. Strict Mode's second run in development) must not reset the chosen hub.
    let ignore = false;
    fetchHubs()
      .then((hubs) => {
        if (ignore) {
          return;
        }
        setLoad({ status: 'loaded', hubs });
        if (hubs.length > 0) {
          setHubId(hubs[0].id);
          setForm(formFor(hubs[0]));
        }
      })
      .catch((error: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: error.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, []);

  if (load.status === 'loading') {
    return <p>A carregar hubs…</p>;
  }
  if (load.status === 'error') {
    return <p role="alert">Não foi possível carregar os hubs: {load.message}</p>;
  }
  if (load.hubs.length === 0 || hubId === null || form === null) {
    return <p>Ainda não existem hubs registados.</p>;
  }

  const hubs = load.hubs;

  function chooseHub(id: number) {
    const hub = hubs.find((h) => h.id === id);
    if (hub) {
      setHubId(id);
      setForm(formFor(hub));
      setFeedback(null);
    }
  }

  function toggleDay(day: DayOfWeek) {
    setForm((current) =>
      current === null
        ? current
        : {
            ...current,
            openDays: current.openDays.includes(day)
              ? current.openDays.filter((d) => d !== day)
              : [...current.openDays, day],
          },
    );
  }

  async function save(event: FormEvent) {
    event.preventDefault();
    if (form === null || hubId === null) {
      return;
    }
    // An empty time reaches the API as null, which would mean open all day: ask for both instead.
    if (!form.allDay && (form.openingTime === '' || form.closingTime === '')) {
      setFeedback({
        kind: 'error',
        message: 'Indique a hora de abertura e a de fecho, ou marque «Aberto 24 horas».',
      });
      return;
    }
    setSaving(true);
    setFeedback(null);
    try {
      const saved = await updateOpeningHours(hubId, {
        openDays: DAYS.map((day) => day.value).filter((day) => form.openDays.includes(day)),
        openingTime: form.allDay ? null : form.openingTime,
        closingTime: form.allDay ? null : form.closingTime,
      });
      setLoad({ status: 'loaded', hubs: hubs.map((h) => (h.id === saved.id ? saved : h)) });
      setForm(formFor(saved));
      const summary = isAlwaysOpen(saved) ? 'sempre aberto' : describeSchedule(saved);
      setFeedback({ kind: 'saved', message: `Horário guardado: ${summary}` });
    } catch (error) {
      setFeedback({ kind: 'error', message: (error as Error).message });
    } finally {
      setSaving(false);
    }
  }

  return (
    <form onSubmit={save}>
      <p>
        <label htmlFor="hub">Hub</label>{' '}
        <select id="hub" value={hubId} onChange={(e) => chooseHub(Number(e.target.value))}>
          {hubs.map((hub) => (
            <option key={hub.id} value={hub.id}>
              {hub.name}
            </option>
          ))}
        </select>
      </p>

      <fieldset>
        <legend>Dias de funcionamento</legend>
        {DAYS.map((day) => (
          <label key={day.value}>
            <input
              type="checkbox"
              checked={form.openDays.includes(day.value)}
              onChange={() => toggleDay(day.value)}
            />{' '}
            {day.label}{' '}
          </label>
        ))}
      </fieldset>

      <fieldset>
        <legend>Horas (em blocos de 15 minutos)</legend>
        <label>
          <input
            type="checkbox"
            checked={form.allDay}
            onChange={(e) => setForm({ ...form, allDay: e.target.checked })}
          />{' '}
          Aberto 24 horas
        </label>{' '}
        <label htmlFor="opening-time">Abre às</label>{' '}
        <input
          id="opening-time"
          type="time"
          step={900}
          value={form.openingTime}
          disabled={form.allDay}
          onChange={(e) => setForm({ ...form, openingTime: e.target.value })}
        />{' '}
        <label htmlFor="closing-time">Fecha às</label>{' '}
        <input
          id="closing-time"
          type="time"
          step={900}
          value={form.closingTime}
          disabled={form.allDay}
          onChange={(e) => setForm({ ...form, closingTime: e.target.value })}
        />
      </fieldset>
      <p>
        <small>
          Com os sete dias e «Aberto 24 horas», o hub fica sempre aberto. As utilizações em curso
          não são afetadas; o residente é avisado se o hub passar a fechar antes do fim previsto.
        </small>
      </p>

      <button type="submit" disabled={saving}>
        Guardar horário
      </button>

      {feedback?.kind === 'saved' && <p role="status">{feedback.message}</p>}
      {feedback?.kind === 'error' && (
        <p role="alert">Não foi possível guardar o horário: {feedback.message}</p>
      )}
    </form>
  );
}
