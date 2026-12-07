import { useCallback, useEffect, useRef, useState } from 'react';
import { Composer } from './components/Composer';
import { EmptyState } from './components/EmptyState';
import { Header } from './components/Header';
import { HistoryPanel } from './components/HistoryPanel';
import { Sheet } from './components/Sheet';
import { SourcesPanel } from './components/SourcesPanel';
import { TurnView } from './components/TurnView';
import { useConversation, type Turn } from './state/useConversation';
import { useHealth } from './state/useHealth';
import { BREAKPOINTS, useMediaQuery } from './state/useMediaQuery';
import { useTheme } from './state/useTheme';

/** Question passée dans l'URL (?q=), lue une fois au chargement. */
function initialQuestion(): string | null {
  const q = new URLSearchParams(window.location.search).get('q');
  return q && q.trim() ? q.trim() : null;
}

export function App() {
  const { state: health } = useHealth();
  const theme = useTheme();
  const conversation = useConversation();
  const isTablet = useMediaQuery(BREAKPOINTS.tablet);
  const isWide = useMediaQuery(BREAKPOINTS.wide);

  const [draft, setDraft] = useState('');
  const [historyOpen, setHistoryOpen] = useState(false);
  const [sourcesOpen, setSourcesOpen] = useState(false);
  const composerRef = useRef<HTMLTextAreaElement>(null);
  const turnRefs = useRef(new Map<string, HTMLElement>());
  const pendingQuestion = useRef(initialQuestion());

  const { ask, turns } = conversation;

  const submit = useCallback(
    (question: string, k?: number) => {
      setDraft('');
      void ask(question, k);
    },
    [ask],
  );

  // ?q= : posée automatiquement seulement en mode mock ; sinon le champ est pré-rempli (quota du LLM).
  useEffect(() => {
    const question = pendingQuestion.current;
    if (!question || health.status === 'loading') {
      return;
    }
    pendingQuestion.current = null;
    if (health.status === 'ok' && health.health.llm.provider === 'mock') {
      submit(question);
    } else {
      setDraft(question);
      composerRef.current?.focus();
    }
  }, [health, submit]);

  // Nouvelle question : elle s'affiche en haut de la zone visible.
  const lastTurnId = turns.at(-1)?.id;
  useEffect(() => {
    if (!lastTurnId) {
      return;
    }
    const element = turnRefs.current.get(lastTurnId);
    const reduced = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    element?.scrollIntoView?.({ block: 'start', behavior: reduced ? 'auto' : 'smooth' });
  }, [lastTurnId]);

  const selectTurn = useCallback(
    (id: string) => {
      conversation.select(id);
      setHistoryOpen(false);
      const element = turnRefs.current.get(id);
      element?.scrollIntoView?.({ block: 'start' });
      element?.focus({ preventScroll: true });
    },
    [conversation],
  );

  const newQuestion = useCallback(() => {
    setHistoryOpen(false);
    setDraft('');
    composerRef.current?.focus();
  }, []);

  const showReference = (turn: Turn, number: number) => {
    conversation.showSource(turn.id, number);
    if (!isTablet) {
      setSourcesOpen(true);
    }
  };

  // Accueil : pas encore de question, le panneau des sources est replié et l'accueil est centré.
  const idle = turns.length === 0;

  const closeHistory = useCallback(() => setHistoryOpen(false), []);
  const closeSources = useCallback(() => setSourcesOpen(false), []);

  const history = (
    <HistoryPanel turns={turns} activeTurnId={conversation.activeTurnId} onSelect={selectTurn} onNewQuestion={newQuestion} />
  );
  const sources = (onClose?: () => void) => (
    <SourcesPanel turn={conversation.activeTurn} highlight={conversation.highlight} onClose={onClose} />
  );

  return (
    <div className="app">
      <a className="skip-link" href="#question">
        Aller à la question
      </a>
      <Header
        health={health}
        theme={theme.choice}
        onCycleTheme={theme.cycle}
        onOpenHistory={isWide ? undefined : () => setHistoryOpen(true)}
        historyCount={turns.length}
      />
      <div className={`layout ${idle ? 'is-idle' : ''}`}>
        {isWide && <aside className="layout__history">{history}</aside>}
        <main className="layout__main">
          <div className="conversation">
            {turns.length === 0 ? (
              <EmptyState onAsk={(question) => submit(question)} />
            ) : (
              <>
                <h1 className="visually-hidden">Conversation</h1>
                {turns.map((turn) => (
                  <TurnView
                    key={turn.id}
                    ref={(element) => {
                      if (element) {
                        turnRefs.current.set(turn.id, element);
                      } else {
                        turnRefs.current.delete(turn.id);
                      }
                    }}
                    turn={turn}
                    active={turn.id === conversation.activeTurnId}
                    activeNumber={
                      conversation.highlight?.turnId === turn.id ? conversation.highlight.number : null
                    }
                    onReference={(number) => showReference(turn, number)}
                    onAsk={(question) => submit(question)}
                    onRetry={() => submit(turn.question, turn.k)}
                    onCancel={conversation.cancel}
                    onShowSources={
                      isTablet
                        ? undefined
                        : () => {
                            conversation.select(turn.id);
                            setSourcesOpen(true);
                          }
                    }
                  />
                ))}
              </>
            )}
          </div>
          <div className="layout__composer">
            <Composer
              ref={composerRef}
              value={draft}
              onChange={setDraft}
              onSubmit={(question) => submit(question)}
              onCancel={conversation.cancel}
              isLoading={conversation.isLoading}
            />
          </div>
        </main>
        {isTablet && !idle && (
          <aside className="layout__sources" aria-label="Sources de la réponse">
            {sources()}
          </aside>
        )}
      </div>
      {!isWide && historyOpen && (
        <Sheet side="left" label="Historique" onClose={closeHistory}>
          {history}
        </Sheet>
      )}
      {!isTablet && sourcesOpen && (
        <Sheet side="bottom" label="Sources" onClose={closeSources}>
          {sources(closeSources)}
        </Sheet>
      )}
    </div>
  );
}
