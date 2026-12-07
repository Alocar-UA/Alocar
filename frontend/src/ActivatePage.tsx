import { useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { activateAccount } from './api';
import { passwordProblem } from './password';

export function ActivatePage() {
  const token = useSearchParams()[0].get('token');
  const navigate = useNavigate();
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  if (!token) {
    return (
      <>
        <h2>Ativar conta</h2>
        <p role="alert">O link de ativação é inválido ou expirou</p>
      </>
    );
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    const problem =
      passwordProblem(password) ??
      (password !== confirmation ? 'As passwords não coincidem' : null);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      await activateAccount(token!, password);
      navigate('/entrar', { state: { activated: true } });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível ativar a conta');
      setBusy(false);
    }
  }

  return (
    <>
      <h2>Ativar conta</h2>
      <form onSubmit={submit}>
        <label>
          Password
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </label>
        <label>
          Confirmar password
          <input
            type="password"
            value={confirmation}
            onChange={(e) => setConfirmation(e.target.value)}
            required
          />
        </label>
        <button type="submit" disabled={busy}>
          Ativar
        </button>
      </form>
      {error && <p role="alert">{error}</p>}
    </>
  );
}
