import type { Hub, Scooter } from './api';

interface HubSelectProps {
  hubs: Hub[];
  hubId: string;
  disabled?: boolean;
  onChoose(id: string): void;
}

/** The resident chooses one of the hubs of the residence (US03, US07). */
export function HubSelect({ hubs, hubId, disabled, onChoose }: HubSelectProps) {
  return (
    <label>
      Hub
      <select value={hubId} disabled={disabled} onChange={(e) => onChoose(e.target.value)}>
        <option value="" disabled>
          Escolha um hub
        </option>
        {hubs.map((hub) => (
          <option key={hub.id} value={hub.id}>
            {hub.name}
          </option>
        ))}
      </select>
    </label>
  );
}

interface ScooterRadiosProps {
  scooters: Scooter[];
  scooterId: string;
  onChoose(id: string): void;
}

/** The resident chooses one of these scooters by its code (US03, US07). */
export function ScooterRadios({ scooters, scooterId, onChoose }: ScooterRadiosProps) {
  return (
    <fieldset>
      <legend>Trotinete</legend>
      {scooters.map((scooter) => (
        <label key={scooter.id}>
          <input
            type="radio"
            name="scooter"
            value={scooter.id}
            checked={scooterId === String(scooter.id)}
            onChange={(e) => onChoose(e.target.value)}
          />
          {scooter.code}
        </label>
      ))}
    </fieldset>
  );
}
