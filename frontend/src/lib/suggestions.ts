/** Questions proposées dans l'état vide et après un refus. Libellés en français, questions en anglais (corpus). */
export interface Suggestion {
  category: string;
  question: string;
}

export const SUGGESTIONS: Suggestion[] = [
  { category: 'Concept', question: 'What is the difference between an interface and an abstract class?' },
  { category: 'Design pattern', question: 'How do I implement the Strategy pattern in Java?' },
  { category: 'Effective Java', question: 'When should I use a builder instead of a constructor?' },
  { category: 'Clean Code', question: 'How many arguments should a function have?' },
  { category: 'Style guide', question: 'How should I name constants in Java?' },
];

/** Conseils de reformulation affichés quand la question sort des sources. */
export const REPHRASING_TIPS = [
  'Nommez le concept Java précis (par exemple « record », « Optional », « equals et hashCode »).',
  'Posez une seule question à la fois, sur Java lui-même plutôt que sur un framework.',
  'Les sources sont en anglais : formuler la question en anglais améliore la recherche.',
];
