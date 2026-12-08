import { NavLink, Route, Routes } from 'react-router-dom';
import { FleetPage } from './FleetPage';
import { HubHoursPage } from './HubHoursPage';
import { HubList } from './HubList';
import { IndicatorsPage } from './IndicatorsPage';
import { MaintenancePage } from './MaintenancePage';

export default function App() {
  return (
    <main>
      <h1>Alocar</h1>
      <p>Veículos partilhados do condomínio</p>
      <nav aria-label="Páginas">
        <NavLink to="/">Hubs</NavLink> | <NavLink to="/gestor/horario">Horário do hub</NavLink> |{' '}
        <NavLink to="/franqueado/frota">Frota</NavLink> |{' '}
        <NavLink to="/franqueado/indicadores">Indicadores</NavLink> |{' '}
        <NavLink to="/franqueado/manutencao">Manutenção</NavLink>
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
        <Route
          path="/franqueado/frota"
          element={
            <>
              <h2>Frota da franquia</h2>
              <FleetPage />
            </>
          }
        />
        <Route
          path="/franqueado/indicadores"
          element={
            <>
              <h2>Indicadores da franquia</h2>
              <IndicatorsPage />
            </>
          }
        />
        <Route
          path="/franqueado/manutencao"
          element={
            <>
              <h2>Tickets de manutenção</h2>
              <MaintenancePage />
            </>
          }
        />
      </Routes>
    </main>
  );
}
