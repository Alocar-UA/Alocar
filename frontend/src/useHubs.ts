import { useEffect, useState } from 'react';
import { fetchHubs, type Hub } from './api';

export type HubsLoad =
  { status: 'loading' } | { status: 'error'; message: string } | { status: 'loaded'; hubs: Hub[] };

/** The hubs the signed-in account sees: a resident's are the ones of the residence (BR2, BR12). */
export function useHubs(): HubsLoad {
  const [load, setLoad] = useState<HubsLoad>({ status: 'loading' });

  useEffect(() => {
    // Strict Mode runs effects twice in development: ignore the answer of the discarded run.
    let ignore = false;
    fetchHubs()
      .then((hubs) => {
        if (!ignore) {
          setLoad({ status: 'loaded', hubs });
        }
      })
      .catch((e: Error) => {
        if (!ignore) {
          setLoad({ status: 'error', message: e.message });
        }
      });
    return () => {
      ignore = true;
    };
  }, []);

  return load;
}
