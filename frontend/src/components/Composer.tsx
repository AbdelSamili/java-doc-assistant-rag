import { ArrowUp, Square } from 'lucide-react';
import { forwardRef, type FormEvent, type KeyboardEvent } from 'react';
import { ICON_MD } from './icons';

export const QUESTION_MIN = 3;
export const QUESTION_MAX = 500;

interface ComposerProps {
  value: string;
  onChange: (value: string) => void;
  onSubmit: (question: string) => void;
  onCancel: () => void;
  isLoading: boolean;
}

export function isValidQuestion(value: string): boolean {
  const length = value.trim().length;
  return length >= QUESTION_MIN && length <= QUESTION_MAX;
}

/** Saisie : Entrée pour envoyer, Maj+Entrée pour une nouvelle ligne, compteur de 3 à 500 caractères. */
export const Composer = forwardRef<HTMLTextAreaElement, ComposerProps>(function Composer(
  { value, onChange, onSubmit, onCancel, isLoading },
  ref,
) {
  const length = value.trim().length;
  const valid = isValidQuestion(value);
  const tooLong = length > QUESTION_MAX;

  const submit = () => {
    if (valid && !isLoading) {
      onSubmit(value.trim());
    }
  };

  const onKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault();
      submit();
    }
  };

  const onFormSubmit = (event: FormEvent) => {
    event.preventDefault();
    submit();
  };

  return (
    <form className="composer" onSubmit={onFormSubmit} aria-label="Poser une question">
      <label htmlFor="question" className="visually-hidden">
        Votre question sur Java
      </label>
      <div className={`composer__box ${tooLong ? 'is-invalid' : ''}`}>
        <textarea
          id="question"
          ref={ref}
          className="composer__input"
          value={value}
          onChange={(event) => onChange(event.target.value)}
          onKeyDown={onKeyDown}
          placeholder="Posez une question sur Java…"
          rows={2}
          maxLength={QUESTION_MAX + 100}
          aria-describedby="question-help question-count"
          aria-invalid={tooLong || undefined}
        />
        <div className="composer__row">
          <p id="question-help" className="composer__help">
            <kbd>Entrée</kbd> pour envoyer · <kbd>Maj</kbd>+<kbd>Entrée</kbd> pour une nouvelle ligne
          </p>
          <span id="question-count" className={`composer__count ${tooLong ? 'is-invalid' : ''}`} aria-live="polite">
            <span className="visually-hidden">Longueur : </span>
            {length}/{QUESTION_MAX}
            {length > 0 && length < QUESTION_MIN && <span className="visually-hidden"> (3 caractères minimum)</span>}
          </span>
          {isLoading ? (
            <button type="button" className="btn btn--secondary btn--icon" onClick={onCancel} aria-label="Annuler la question en cours">
              <Square {...ICON_MD} />
            </button>
          ) : (
            <button type="submit" className="btn btn--primary btn--icon" disabled={!valid} aria-label="Envoyer la question">
              <ArrowUp {...ICON_MD} />
            </button>
          )}
        </div>
      </div>
    </form>
  );
});
