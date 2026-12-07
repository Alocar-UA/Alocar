import { useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { fetchMe, login } from './api';
import { homeFor, ROUTE_ROLES, useSession } from './SessionContext';

interface LoginState {
  from?: string;
  activated?: boolean;
}

export function LoginPage() {
  const { signIn } = useSession();
  const navigate = useNavigate();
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
      const { from } = state;
      const target = from && ROUTE_ROLES[from]?.includes(me.role) ? from : homeFor(me.role);
      navigate(target, { replace: true });
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível entrar');
      setBusy(false);
    }
  }

  return (
    <>
      <h2>Entrar</h2>
      {state.activated && <p>Conta ativada. Já pode entrar.</p>}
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
