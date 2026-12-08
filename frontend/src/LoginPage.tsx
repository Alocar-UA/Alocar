import { useState, type FormEvent } from 'react';
import { useLocation } from 'react-router-dom';
import { fetchMe, login } from './api';
import { useSession } from './SessionContext';

interface LoginState {
  activated?: boolean;
  /** The residence a resident just joined through its join link (US01). */
  joined?: string;
}

export function LoginPage() {
  const { signIn } = useSession();
  const state = (useLocation().state ?? {}) as LoginState;
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function submit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      const { token, expiresAt } = await login(email, password);
      const me = await fetchMe(token);
      signIn({ token, expiresAt, me });
      // EnterRoute sees the new session and sends the user on.
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível entrar');
      setBusy(false);
    }
  }

  return (
    <>
      <h2>Entrar</h2>
      {state.activated && <p>Conta ativada. Já pode entrar.</p>}
      {state.joined && <p>Conta criada na {state.joined}. Já pode entrar.</p>}
      <form onSubmit={submit}>
        <label>
          Email
          <input
            type="email"
            autoComplete="username"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </label>
        <label>
          Password
          <input
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </label>
        <button type="submit" disabled={busy}>
          Entrar
        </button>
      </form>
      {error && <p role="alert">{error}</p>}
    </>
  );
}
