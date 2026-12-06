import { AlertTriangle } from 'lucide-react';
import { ICON_MD } from './icons';

/** Réponse partielle : ce que les sources ne couvrent pas (les remarques du modèle). */
export function PartialBanner({ caveats }: { caveats: string[] }) {
  return (
    <div className="banner banner--warning" role="note" aria-label="Réponse partielle">
      <AlertTriangle {...ICON_MD} className="banner__icon" />
      <div>
        <p className="banner__title">Réponse partielle</p>
        {caveats.length > 0 ? (
          <>
            <p>Les sources indexées ne couvrent qu'une partie de la question. Ce qui manque :</p>
            <ul>
              {caveats.map((caveat, index) => (
                <li key={index}>{caveat}</li>
              ))}
            </ul>
          </>
        ) : (
          <p>Les sources indexées ne couvrent qu'une partie de la question : vérifiez le reste ailleurs.</p>
        )}
      </div>
    </div>
  );
}
