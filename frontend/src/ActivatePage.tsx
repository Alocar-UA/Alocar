import { useEffect, useState, type FormEvent } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { activateAccount } from './api';
import { passwordProblem } from './password';
import { useSession } from './SessionContext';

const STORAGE_KEY = 'alocar.activation';

export function ActivatePage() {
  const [searchParams] = useSearchParams();
  const { signOut } = useSession();
  const [urlToken] = useState(() => searchParams.get('token'));
  const [token] = useState(() => {
    // Keep the token for this tab, so a reload of the cleaned address can still activate.
    if (urlToken) {
      sessionStorage.setItem(STORAGE_KEY, urlToken);
      return urlToken;
    }
    return sessionStorage.getItem(STORAGE_KEY);
  });
  const navigate = useNavigate();
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    // Keep the one-time token out of the address bar, history and later Referer/log entries.
    window.history.replaceState(null, '', '/ativar');
    // Whoever opens an activation link is not the person who was signed in on this tab.
    if (urlToken) {
      signOut();
    }
  }, [urlToken, signOut]);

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
      sessionStorage.removeItem(STORAGE_KEY);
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
