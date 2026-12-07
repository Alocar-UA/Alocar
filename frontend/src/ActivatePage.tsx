import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { activateAccount } from './api';
import { passwordProblem } from './password';

export function ActivatePage() {
  const [searchParams] = useSearchParams();
  const [token] = useState(() => searchParams.get('token'));
  const navigate = useNavigate();
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    // Keep the one-time token out of the address bar, history and later Referer/log entries.
    window.history.replaceState(null, '', '/ativar');
  }, []);

  if (!token) {
    return (
      <>
        <h2>Ativar conta</h2>
        <p role="alert">O link de ativação é inválido ou expirou</p>
      </>
    );
  }

  const activationToken = token;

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
      await activateAccount(activationToken, password);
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
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </label>
        <label>
          Confirmar password
          <input
            type="password"
            autoComplete="new-password"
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
