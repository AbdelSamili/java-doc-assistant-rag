import { useCallback, useEffect, useReducer, useRef } from 'react';
import { ApiError, isApiError } from '../api/client';
import { ask as askApi } from '../api/endpoints';
import type { AskResponse } from '../api/types';

/**
 * Étapes affichées pendant le chargement. L'API ne transmet pas son avancement : « searching » devient
 * « generating » au bout de {@link GENERATING_AFTER_MS}, par une minuterie côté navigateur. Les vraies durées
 * (recherche, LLM) s'affichent sous la réponse.
 */
export type LoadingPhase = 'searching' | 'generating';
export const GENERATING_AFTER_MS = 800;

export type Turn =
  | { id: string; question: string; k: number; askedAt: number; status: 'loading'; phase: LoadingPhase }
  | { id: string; question: string; k: number; askedAt: number; status: 'done'; response: AskResponse }
  | { id: string; question: string; k: number; askedAt: number; status: 'error'; error: ApiError }
  | { id: string; question: string; k: number; askedAt: number; status: 'cancelled' };

export interface Highlight {
  turnId: string;
  number: number;
  /** Change à chaque clic : un second clic sur la même référence remet le focus sur la source. */
  nonce: number;
}

export interface ConversationState {
  turns: Turn[];
  activeTurnId: string | null;
  highlight: Highlight | null;
}

type Action =
  | { type: 'asked'; turn: Turn }
  | { type: 'phase'; id: string; phase: LoadingPhase }
  | { type: 'answered'; id: string; response: AskResponse }
  | { type: 'failed'; id: string; error: ApiError }
  | { type: 'cancelled'; id: string }
  | { type: 'select'; id: string }
  | { type: 'highlight'; turnId: string; number: number };

export const DEFAULT_K = 5;

function update(turns: Turn[], id: string, change: (turn: Turn) => Turn): Turn[] {
  return turns.map((turn) => (turn.id === id ? change(turn) : turn));
}

function base(turn: Turn) {
  return { id: turn.id, question: turn.question, k: turn.k, askedAt: turn.askedAt };
}

export function conversationReducer(state: ConversationState, action: Action): ConversationState {
  switch (action.type) {
    case 'asked':
      return { turns: [...state.turns, action.turn], activeTurnId: action.turn.id, highlight: null };
    case 'phase':
      return {
        ...state,
        turns: update(state.turns, action.id, (turn) => (turn.status === 'loading' ? { ...turn, phase: action.phase } : turn)),
      };
    case 'answered':
      return {
        ...state,
        turns: update(state.turns, action.id, (turn) =>
          turn.status === 'loading' ? { ...base(turn), status: 'done', response: action.response } : turn,
        ),
      };
    case 'failed':
      return {
        ...state,
        turns: update(state.turns, action.id, (turn) =>
          turn.status === 'loading' ? { ...base(turn), status: 'error', error: action.error } : turn,
        ),
      };
    case 'cancelled':
      return {
        ...state,
        turns: update(state.turns, action.id, (turn) => (turn.status === 'loading' ? { ...base(turn), status: 'cancelled' } : turn)),
      };
    case 'select':
      return state.activeTurnId === action.id ? state : { ...state, activeTurnId: action.id, highlight: null };
    case 'highlight':
      return {
        ...state,
        activeTurnId: action.turnId,
        highlight: { turnId: action.turnId, number: action.number, nonce: (state.highlight?.nonce ?? 0) + 1 },
      };
  }
}

let sequence = 0;
function nextId(): string {
  sequence += 1;
  return `turn-${Date.now().toString(36)}-${sequence}`;
}

/**
 * Conversation de la session : une question à la fois. Une nouvelle question annule la précédente
 * (AbortController) ; {@link cancel} annule celle en cours.
 */
export function useConversation(askFn: typeof askApi = askApi) {
  const [state, dispatch] = useReducer(conversationReducer, { turns: [], activeTurnId: null, highlight: null });
  const pending = useRef<{ id: string; controller: AbortController; timer: number } | null>(null);

  const stopPending = useCallback(() => {
    const current = pending.current;
    if (current) {
      window.clearTimeout(current.timer);
      current.controller.abort();
      dispatch({ type: 'cancelled', id: current.id });
      pending.current = null;
    }
  }, []);

  const ask = useCallback(
    async (question: string, k: number = DEFAULT_K) => {
      stopPending();
      const id = nextId();
      const controller = new AbortController();
      const timer = window.setTimeout(() => dispatch({ type: 'phase', id, phase: 'generating' }), GENERATING_AFTER_MS);
      pending.current = { id, controller, timer };
      dispatch({ type: 'asked', turn: { id, question: question.trim(), k, askedAt: Date.now(), status: 'loading', phase: 'searching' } });
      try {
        const response = await askFn({ question: question.trim(), k }, controller.signal);
        dispatch({ type: 'answered', id, response });
      } catch (error) {
        const apiError = isApiError(error) ? error : new ApiError('http');
        if (apiError.kind === 'aborted') {
          dispatch({ type: 'cancelled', id });
        } else {
          dispatch({ type: 'failed', id, error: apiError });
        }
      } finally {
        window.clearTimeout(timer);
        if (pending.current?.id === id) {
          pending.current = null;
        }
      }
    },
    [askFn, stopPending],
  );

  useEffect(() => () => pending.current?.controller.abort(), []);

  const select = useCallback((id: string) => dispatch({ type: 'select', id }), []);
  const showSource = useCallback((turnId: string, number: number) => dispatch({ type: 'highlight', turnId, number }), []);

  const activeTurn = state.turns.find((turn) => turn.id === state.activeTurnId) ?? null;
  const isLoading = state.turns.some((turn) => turn.status === 'loading');

  return { ...state, activeTurn, isLoading, ask, cancel: stopPending, select, showSource };
}
