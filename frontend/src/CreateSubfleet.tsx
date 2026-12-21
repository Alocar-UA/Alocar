import { useState, type FormEvent } from 'react';
import { createSubfleet, type Subfleet } from './api';
import type { Feedback } from './feedback';

interface Props {
  franchiseId: number;
  onCreated(subfleet: Subfleet): void;
  onFeedback(feedback: Feedback): void;
}

/** US10 (UC8): the franchisee creates the subfleet of a client residence or condominium. */
export function CreateSubfleet({ franchiseId, onCreated, onFeedback }: Props) {
  const [name, setName] = useState('');
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    onFeedback(null);
    try {
      const { id, name: createdName } = await createSubfleet(franchiseId, name);
      setName('');
      onCreated({ id, franchiseId, name: createdName });
    } catch (error) {
      onFeedback({
        kind: 'error',
        message: `Não foi possível criar a subfrota: ${(error as Error).message}`,
      });
    } finally {
      setBusy(false);
    }
  }

  return (
    <>
      <h3>Criar subfrota</h3>
      <form onSubmit={submit}>
        <label htmlFor="subfleet-name">Nome da subfrota</label>{' '}
        <input
          id="subfleet-name"
          required
          maxLength={100}
          value={name}
          onChange={(e) => setName(e.target.value)}
        />{' '}
        <button type="submit" disabled={busy}>
          Criar subfrota
        </button>
        <p>
          <small>
            Uma subfrota por residência ou condomínio cliente. Fica logo com um link de adesão
            ativo.
          </small>
        </p>
      </form>
    </>
  );
}
