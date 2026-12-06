import { CircleAlert, RotateCcw } from 'lucide-react';
import type { ApiError } from '../api/client';
import { describeError } from '../api/errors';
import { useCountdown } from '../state/useCountdown';
import { ICON_MD, ICON_SM } from './icons';

interface ErrorViewProps {
  error: ApiError;
  onRetry: () => void;
}

/** Erreur d'une question : cause, action, compte à rebours si l'API a donné Retry-After, bouton Réessayer. */
export function ErrorView({ error, onRetry }: ErrorViewProps) {
  const message = describeError(error);
  const remaining = useCountdown(error.retryAfterSeconds);
  const waiting = remaining > 0;

  return (
    <div className="banner banner--danger" role="alert">
      <CircleAlert {...ICON_MD} className="banner__icon" />
      <div className="banner__content">
        <p className="banner__title">{message.title}</p>
        <p>{message.message}</p>
        {message.action && (
          <p className="banner__action">
            <code>{message.action}</code>
          </p>
        )}
        {error.retryAfterSeconds !== undefined && (
          <p className="banner__countdown" aria-live="polite">
            {waiting ? `Nouvel essai possible dans ${remaining} s.` : 'Vous pouvez réessayer.'}
          </p>
        )}
        {message.retryable && (
          <button type="button" className="btn btn--secondary btn--sm" onClick={onRetry} disabled={waiting}>
            <RotateCcw {...ICON_SM} />
            Réessayer
          </button>
        )}
      </div>
    </div>
  );
}
