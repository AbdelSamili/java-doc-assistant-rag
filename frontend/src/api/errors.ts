import type { ApiError } from './client';

/** Message affiché pour une erreur : cause, action à mener, et si « Réessayer » a un sens. */
export interface ErrorMessage {
  title: string;
  message: string;
  /** Commande ou geste à faire, affiché en évidence (ex. docker compose up -d). */
  action?: string;
  retryable: boolean;
}

/** Messages en français pour chaque type d'erreur de l'API (jamais le texte brut du serveur, sauf la validation). */
export function describeError(error: ApiError): ErrorMessage {
  switch (error.kind) {
    case 'validation':
      return {
        title: 'Question invalide',
        message: error.fieldErrors.length > 0 ? error.fieldErrors.join(' ; ') : 'La question doit faire de 3 à 500 caractères.',
        retryable: false,
      };
    case 'rate-limit':
      return {
        title: 'Trop de questions en peu de temps',
        message: 'Une limite protège le quota du modèle de langage. Vous pourrez reposer une question à la fin du décompte.',
        retryable: true,
      };
    case 'llm-quota':
      return {
        title: 'Quota du fournisseur épuisé',
        message: 'Le quota gratuit du modèle de langage est atteint. Réessayez plus tard, ou passez en mode démo.',
        action: 'set LLM_PROVIDER=mock',
        retryable: true,
      };
    case 'llm-error':
      return {
        title: 'Le modèle de langage a échoué',
        message: 'Le fournisseur a renvoyé une erreur ou une réponse inutilisable. Une nouvelle tentative suffit souvent.',
        retryable: true,
      };
    case 'timeout':
      return error.status === 0
        ? {
            title: 'Délai dépassé',
            message: "L'API n'a pas répondu à temps. Le modèle est peut-être surchargé : réessayez dans un instant.",
            retryable: true,
          }
        : {
            title: 'Délai dépassé',
            message: "Le fournisseur du modèle de langage n'a pas répondu à temps. Réessayez dans un instant.",
            retryable: true,
          };
    case 'store':
      return {
        title: 'Base vectorielle injoignable',
        message: 'PostgreSQL (pgvector) ne répond pas. Lancez la base, puis réessayez.',
        action: 'docker compose up -d',
        retryable: true,
      };
    case 'index':
      return {
        title: 'Index absent',
        message: "L'index du corpus n'a pas été construit. Lancez l'ingestion, puis réessayez.",
        action: 'mvn spring-boot:run -Dspring-boot.run.profiles=ingest',
        retryable: true,
      };
    case 'unreachable':
      return {
        title: 'API injoignable',
        message: "Le backend ne répond pas à l'adresse configurée (VITE_API_URL). Démarrez-le, puis réessayez.",
        action: 'mvn spring-boot:run',
        retryable: true,
      };
    case 'aborted':
      return { title: 'Question annulée', message: 'La requête a été annulée.', retryable: true };
    case 'internal':
      return { title: 'Erreur interne', message: 'Le serveur a rencontré une erreur inattendue. Réessayez.', retryable: true };
    default:
      return {
        title: 'Erreur inattendue',
        message: `L'API a répondu avec le statut ${error.status || 'inconnu'}.`,
        retryable: true,
      };
  }
}
