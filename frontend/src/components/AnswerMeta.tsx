import type { AskResponse } from '../api/types';
import { formatDuration, formatInteger } from '../lib/format';

/** Coût discret sous la réponse : temps de recherche, temps du LLM, tokens. */
export function AnswerMeta({ response }: { response: AskResponse }) {
  const { timings, usage } = response;
  const totalTokens = usage.inputTokens + usage.outputTokens + usage.thoughtTokens;
  const items = [
    `Recherche ${formatDuration(timings.searchMs)}`,
    response.fromCache ? 'LLM : réponse en cache' : `LLM ${formatDuration(timings.llmMs)}`,
    `${formatInteger(totalTokens)} jetons`,
    `modèle ${response.model}`,
  ];
  return (
    <p className="meta" title={`Entrée ${usage.inputTokens}, sortie ${usage.outputTokens}, raisonnement ${usage.thoughtTokens}, appels au LLM ${usage.llmCalls}`}>
      {items.map((item, index) => (
        <span key={index}>{item}</span>
      ))}
    </p>
  );
}
