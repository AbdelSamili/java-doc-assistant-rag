import { useCallback, useEffect, useState } from 'react';
import { ApiError, isApiError } from '../api/client';
import { getHealth } from '../api/endpoints';
import type { HealthResponse } from '../api/types';

export type HealthState =
  | { status: 'loading' }
  | { status: 'ok'; health: HealthResponse }
  | { status: 'error'; error: ApiError };

const REFRESH_MS = 30_000;

/** État de l'API (/health), rafraîchi toutes les 30 s. */
export function useHealth() {
  const [state, setState] = useState<HealthState>({ status: 'loading' });

  const refresh = useCallback(async (signal?: AbortSignal) => {
    try {
      const health = await getHealth(signal);
      setState({ status: 'ok', health });
    } catch (error) {
      if (isApiError(error) && error.kind === 'aborted') {
        return;
      }
      setState({ status: 'error', error: isApiError(error) ? error : new ApiError('unreachable') });
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    void refresh(controller.signal);
    const timer = window.setInterval(() => void refresh(controller.signal), REFRESH_MS);
    return () => {
      controller.abort();
      window.clearInterval(timer);
    };
  }, [refresh]);

  return { state, refresh };
}
