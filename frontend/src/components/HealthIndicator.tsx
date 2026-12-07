import { ChevronDown } from 'lucide-react';
import { describeError } from '../api/errors';
import { formatInteger } from '../lib/format';
import type { HealthState } from '../state/useHealth';
import { ICON_SM } from './icons';

/** État de l'API dans l'en-tête : pastille + libellé, détail (base, passages, LLM, reranker) au clic. */
export function HealthIndicator({ state }: { state: HealthState }) {
  if (state.status === 'loading') {
    return (
      <div className="health" aria-live="polite">
        <span className="health__summary is-static">
          <span className="health__dot is-pending" aria-hidden="true" />
          <span className="health__label">Connexion à l'API…</span>
        </span>
      </div>
    );
  }

  if (state.status === 'error') {
    const message = describeError(state.error);
    return (
      <details className="health">
        <summary className="health__summary">
          <span className="health__dot is-down" aria-hidden="true" />
          <span className="health__label">API injoignable</span>
          <ChevronDown {...ICON_SM} className="health__chevron" />
        </summary>
        <div className="health__panel" role="status">
          <p>{message.message}</p>
          {message.action && <code>{message.action}</code>}
        </div>
      </details>
    );
  }

  const { health } = state;
  const up = health.status === 'UP';
  // Fournisseur réel renvoyé par /health ; le modèle seulement s'il diffère (en mock, les deux valent « mock »).
  // En mock, le badge « Mode démo » de l'en-tête le dit déjà : le résumé ne le répète pas (il reste dans le détail).
  const isMock = health.llm.provider === 'mock';
  const llm = health.llm.model === health.llm.provider ? health.llm.provider : `${health.llm.provider} · ${health.llm.model}`;
  return (
    <details className="health">
      <summary className="health__summary">
        <span className={`health__dot ${up ? 'is-up' : 'is-degraded'}`} aria-hidden="true" />
        <span className="health__label">{up ? 'API en ligne' : 'API dégradée'}</span>
        <span className="health__inline">
          <span>{health.store}</span>
          {health.chunkCount !== null && <span>{formatInteger(health.chunkCount)} passages</span>}
          {!isMock && <span className="mono">{llm}</span>}
        </span>
        <ChevronDown {...ICON_SM} className="health__chevron" />
      </summary>
      <div className="health__panel">
        <dl className="health__list">
          <div>
            <dt>Base vectorielle</dt>
            <dd>
              {health.store}
              {health.storeReachable ? '' : ' (injoignable)'}
            </dd>
          </div>
          <div>
            <dt>Passages indexés</dt>
            <dd>{health.chunkCount === null ? 'index absent' : formatInteger(health.chunkCount)}</dd>
          </div>
          <div>
            <dt>Fournisseur LLM</dt>
            <dd>{health.llm.provider}</dd>
          </div>
          <div>
            <dt>Modèle</dt>
            <dd className="mono">{health.llm.model}</dd>
          </div>
          <div>
            <dt>Reranker</dt>
            <dd>{health.rerankerActive ? 'actif' : 'inactif'}</dd>
          </div>
        </dl>
        {!health.storeReachable && <code>docker compose up -d</code>}
      </div>
    </details>
  );
}
