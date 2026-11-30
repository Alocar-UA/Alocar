import { NavLink, Route, Routes } from 'react-router-dom';
import { HubHoursPage } from './HubHoursPage';
import { HubList } from './HubList';

export default function App() {
  return (
    <main>
      <h1>Alocar</h1>
      <p>Veículos partilhados do condomínio</p>
      <nav aria-label="Páginas">
        <NavLink to="/">Hubs</NavLink> | <NavLink to="/gestor/horario">Horário do hub</NavLink>
      </nav>
      <Routes>
        <Route
          path="/"
          element={
            <>
              <h2>Hubs</h2>
              <HubList />
            </>
          }
        />
        <Route
          path="/gestor/horario"
          element={
            <>
              <h2>Horário do hub</h2>
              <HubHoursPage />
            </>
          }
        />
      </Routes>
    </main>
  );
}
