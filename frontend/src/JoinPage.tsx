import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { signUp } from './api';
import { passwordProblem } from './password';

const STORAGE_KEY = 'alocar.join';

/** US01: a resident creates an account through the residence's join link. Public page. */
export function JoinPage() {
  const [searchParams] = useSearchParams();
  const [token] = useState(() => {
    // Keep the token for this tab, so a reload of the cleaned address can still create the account.
    const urlToken = searchParams.get('token');
    if (urlToken) {
      sessionStorage.setItem(STORAGE_KEY, urlToken);
      return urlToken;
    }
    return sessionStorage.getItem(STORAGE_KEY);
  });
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [subfleetName, setSubfleetName] = useState<string | null>(null);

  useEffect(() => {
    // Keep the join token out of the address bar, history and later Referer/log entries.
    window.history.replaceState(null, '', '/aderir');
  }, []);

  if (!token) {
    return (
      <>
        <h2>Criar conta</h2>
        <p role="alert">Link de adesão inválido</p>
      </>
    );
  }

  if (subfleetName !== null) {
    return (
      <>
        <h2>Criar conta</h2>
        <p role="status">Conta criada na residência {subfleetName}.</p>
        <p>
          <Link to="/entrar">Entrar</Link>
        </p>
      </>
    );
  }

  const joinToken = token;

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
      const resident = await signUp(joinToken, name, email, password);
      sessionStorage.removeItem(STORAGE_KEY);
      setSubfleetName(resident.subfleetName);
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Não foi possível criar a conta');
      setBusy(false);
    }
  }

  return (
    <>
      <h2>Criar conta</h2>
      <form onSubmit={submit}>
        <label>
          Nome
          <input
            autoComplete="name"
            value={name}
            onChange={(e) => setName(e.target.value)}
            maxLength={100}
            required
          />
        </label>
        <label>
          Email
          <input
            type="email"
            autoComplete="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            maxLength={254}
            required
          />
        </label>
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
          Criar conta
        </button>
      </form>
      {error && <p role="alert">{error}</p>}
    </>
  );
}
