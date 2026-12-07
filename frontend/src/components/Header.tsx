import { History, Monitor, Moon, Sun } from 'lucide-react';
import type { ThemeChoice } from '../state/useTheme';
import type { HealthState } from '../state/useHealth';
import { HealthIndicator } from './HealthIndicator';
import { ICON_MD } from './icons';

interface HeaderProps {
  health: HealthState;
  theme: ThemeChoice;
  onCycleTheme: () => void;
  /** Affiché quand l'historique n'est pas dans la mise en page (moins de 1280 px). */
  onOpenHistory?: () => void;
  historyCount: number;
}

const THEME_LABELS: Record<ThemeChoice, string> = { light: 'clair', dark: 'sombre', system: 'du système' };

/** En-tête : nom du produit, état de l'API, mode démo, historique (tiroir), thème. */
export function Header({ health, theme, onCycleTheme, onOpenHistory, historyCount }: HeaderProps) {
  const isMock = health.status === 'ok' && health.health.llm.provider === 'mock';
  const ThemeIcon = theme === 'light' ? Sun : theme === 'dark' ? Moon : Monitor;
  return (
    <header className="header">
      {onOpenHistory && (
        <button type="button" className="btn btn--ghost btn--icon" onClick={onOpenHistory} aria-label={`Historique (${historyCount})`}>
          <History {...ICON_MD} />
        </button>
      )}
      <a className="brand" href="/" aria-label="JavaDocAssistant, accueil">
        <span className="brand__mark" aria-hidden="true">
          JD
        </span>
        <span className="brand__name" aria-hidden="true">
          JavaDoc<span className="brand__suffix">Assistant</span>
        </span>
      </a>
      <div className="header__status">
        <HealthIndicator state={health} />
        {isMock && (
          <span className="badge badge--warning" title="LLM_PROVIDER=mock : les réponses sont simulées, aucun modèle n'est appelé">
            Mode démo<span className="badge__long"> · réponses simulées</span>
          </span>
        )}
      </div>
      <button
        type="button"
        className="btn btn--ghost btn--icon"
        onClick={onCycleTheme}
        aria-label={`Thème ${THEME_LABELS[theme]} : changer de thème`}
        title={`Thème ${THEME_LABELS[theme]}`}
      >
        <ThemeIcon {...ICON_MD} />
      </button>
    </header>
  );
}
