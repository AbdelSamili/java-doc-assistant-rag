import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from './api/client';
import * as endpoints from './api/endpoints';
import { App } from './App';
import { answered, health, partial, refused, searchResult } from './test/fixtures';

vi.mock('./api/endpoints', () => ({
  getHealth: vi.fn(),
  getSources: vi.fn(),
  ask: vi.fn(),
  search: vi.fn(),
}));

const api = vi.mocked(endpoints);

beforeEach(() => {
  api.getHealth.mockResolvedValue(health());
  api.ask.mockResolvedValue(answered());
  api.search.mockResolvedValue(searchResult());
});

async function askQuestion(question = 'How do I build widgets?') {
  const user = userEvent.setup();
  render(<App />);
  await screen.findByText('API en ligne');
  await user.type(screen.getByLabelText('Votre question sur Java'), question);
  await user.keyboard('{Enter}');
  return user;
}

describe('état vide et en-tête', () => {
  it('shows the title, the explanation and five clickable suggestions', async () => {
    const user = userEvent.setup();
    render(<App />);

    expect(screen.getByRole('heading', { level: 1, name: 'Posez une question sur Java' })).toBeInTheDocument();
    const suggestions = screen.getAllByRole('button').filter((button) => button.classList.contains('suggestion'));
    expect(suggestions).toHaveLength(5);
    for (const category of ['Concept', 'Design pattern', 'Effective Java', 'Clean Code', 'Style guide']) {
      expect(screen.getByText(category)).toBeInTheDocument();
    }

    await user.click(screen.getByRole('button', { name: /builder instead of a constructor/ }));
    expect(api.ask).toHaveBeenCalledWith({ question: 'When should I use a builder instead of a constructor?', k: 5 }, expect.any(AbortSignal));
  });

  it('in mock mode shows the real provider from /health and the demo badge', async () => {
    render(<App />);

    expect(await screen.findByText('Mode démo')).toBeInTheDocument();
    expect(screen.getByText('4 318 passages')).toBeInTheDocument();
    // Le badge dit déjà « mock » : le résumé ne le répète pas, le détail donne le fournisseur réel.
    const details = screen.getByText('API en ligne').closest('details')!;
    expect(details.querySelector('summary')).not.toHaveTextContent('mock');
    expect(details).toHaveTextContent('Fournisseur LLMmock');
    expect(details).not.toHaveTextContent('groq');
  });

  it('with Groq shows provider and model, without the demo badge', async () => {
    api.getHealth.mockResolvedValue(health('groq', 'openai/gpt-oss-120b'));
    render(<App />);

    expect(await screen.findByText('groq · openai/gpt-oss-120b')).toBeInTheDocument();
    expect(screen.queryByText('Mode démo')).not.toBeInTheDocument();
  });

  it('says when the API is unreachable', async () => {
    api.getHealth.mockRejectedValue(new ApiError('unreachable'));
    render(<App />);

    expect(await screen.findByText('API injoignable')).toBeInTheDocument();
  });
});

describe('?q= dans l’URL', () => {
  it('is asked automatically in mock mode', async () => {
    window.history.replaceState(null, '', '/?q=How%20do%20I%20build%20widgets%3F');
    render(<App />);

    await waitFor(() => expect(api.ask).toHaveBeenCalledWith({ question: 'How do I build widgets?', k: 5 }, expect.any(AbortSignal)));
  });

  it('only fills the field with a real provider, to spare the quota', async () => {
    api.getHealth.mockResolvedValue(health('groq', 'openai/gpt-oss-120b'));
    window.history.replaceState(null, '', '/?q=How%20do%20I%20build%20widgets%3F');
    render(<App />);

    await waitFor(() => expect(screen.getByLabelText('Votre question sur Java')).toHaveValue('How do I build widgets?'));
    expect(api.ask).not.toHaveBeenCalled();
  });

  it('only fills the field when /health fails', async () => {
    api.getHealth.mockRejectedValue(new ApiError('unreachable'));
    window.history.replaceState(null, '', '/?q=widgets%20please');
    render(<App />);

    await waitFor(() => expect(screen.getByLabelText('Votre question sur Java')).toHaveValue('widgets please'));
    expect(api.ask).not.toHaveBeenCalled();
  });
});

describe('saisie', () => {
  it('Enter sends, Shift+Enter adds a new line, the counter follows', async () => {
    const user = userEvent.setup();
    render(<App />);
    const input = screen.getByLabelText('Votre question sur Java');

    await user.type(input, 'ab');
    expect(screen.getByRole('button', { name: 'Envoyer la question' })).toBeDisabled();
    expect(screen.getByText(/2\/500/)).toBeInTheDocument();

    await user.type(input, 'c{Shift>}{Enter}{/Shift}d');
    expect(input).toHaveValue('abc\nd');
    expect(api.ask).not.toHaveBeenCalled();

    await user.keyboard('{Enter}');
    expect(api.ask).toHaveBeenCalledWith({ question: 'abc\nd', k: 5 }, expect.any(AbortSignal));
    await waitFor(() => expect(input).toHaveValue(''));
  });

  it('refuses more than 500 characters', async () => {
    const user = userEvent.setup();
    render(<App />);
    const input = screen.getByLabelText('Votre question sur Java');

    await user.click(input);
    await user.paste('a'.repeat(501));

    expect(input).toHaveAttribute('aria-invalid', 'true');
    expect(screen.getByRole('button', { name: 'Envoyer la question' })).toBeDisabled();
    await user.keyboard('{Enter}');
    expect(api.ask).not.toHaveBeenCalled();
  });
});

describe('réponse', () => {
  it('ANSWERED is shown in five titled blocks with the cost below', async () => {
    await askQuestion();

    for (const title of ['Explication', 'Bonne pratique', 'Exemple de code', 'Erreurs à éviter', 'Sources']) {
      expect(await screen.findByRole('heading', { level: 3, name: title })).toBeInTheDocument();
    }
    expect(screen.getByText('Recherche 120 ms')).toBeInTheDocument();
    expect(screen.getByText('LLM 2,1 s')).toBeInTheDocument();
    expect(screen.getByText('1 830 jetons')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copier le code' })).toBeInTheDocument();
    expect(screen.getByLabelText(/Exemple de code java, 3 lignes/)).toBeInTheDocument();
  });

  it('a reference [2] highlights source 2 in the sources panel', async () => {
    const user = await askQuestion();
    const panel = screen.getByRole('complementary', { name: 'Sources de la réponse' });

    await user.click((await screen.findAllByRole('button', { name: 'Source 2 : Gadgets' }))[0]);

    const item = within(panel).getByRole('listitem', { name: 'Source 2 : Gadgets' });
    expect(item).toHaveAttribute('aria-current', 'true');
    expect(item).toHaveFocus();
    expect(within(panel).getByRole('listitem', { name: 'Source 1 : The Widget Book' })).not.toHaveAttribute('aria-current');
    expect(within(item).getByRole('link', { name: /dev\.java/ })).toHaveAttribute('href', 'https://dev.java/learn/gadgets/#creating');
  });

  it('the sources panel shows type, location, pages, excerpt for a book and scores', async () => {
    await askQuestion();
    const panel = screen.getByRole('complementary', { name: 'Sources de la réponse' });
    const book = await within(panel).findByRole('listitem', { name: 'Source 1 : The Widget Book' });

    expect(book).toHaveTextContent('Livre');
    expect(book).toHaveTextContent('2 Widgets › Item 1: Build widgets');
    expect(book).toHaveTextContent('p. 10-12');
    expect(book).toHaveTextContent('A widget builder collects optional settings');
    expect(book).toHaveTextContent('score 0,71');
    expect(book).toHaveTextContent('reranker 3,20');
    expect(within(panel).getByRole('listitem', { name: 'Source 2 : Gadgets' })).toHaveTextContent('Documentation officielle');
  });

  it('copies the whole answer as Markdown', async () => {
    const user = await askQuestion();

    await user.click(await screen.findByRole('button', { name: /Copier en Markdown/ }));

    const copied = await navigator.clipboard.readText();
    expect(copied).toContain('# How do I build widgets?');
    expect(copied).toContain('## Exemple de code\n\n```java');
    expect(copied).toContain('2. [Gadgets](https://dev.java/learn/gadgets/#creating)');
    expect((await screen.findAllByText('Copié')).length).toBeGreaterThan(0);
  });

  it('PARTIAL shows a banner with what is missing', async () => {
    api.ask.mockResolvedValue(partial());
    await askQuestion();

    const banner = await screen.findByRole('note', { name: 'Réponse partielle' });
    expect(banner).toHaveTextContent('The passages do not cover thread safety.');
    expect(screen.getByRole('heading', { level: 3, name: 'Explication' })).toBeInTheDocument();
  });

  it('REFUSED gives a clear message and suggestions, without fake content', async () => {
    api.ask.mockResolvedValueOnce(refused());
    const user = await askQuestion('How do I configure Hibernate?');

    expect(await screen.findByRole('heading', { name: 'Pas de réponse dans les sources' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Exemple de code' })).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Bonne pratique' })).not.toBeInTheDocument();
    expect(screen.getByText(/formuler la question en anglais/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: /Strategy pattern/ }));
    expect(api.ask).toHaveBeenLastCalledWith({ question: 'How do I implement the Strategy pattern in Java?', k: 5 }, expect.any(AbortSignal));
  });
});

describe('chargement et annulation', () => {
  it('shows the steps and a skeleton, and can be cancelled', async () => {
    api.ask.mockImplementation(
      (_body, signal) =>
        new Promise((_resolve, reject) => {
          signal?.addEventListener('abort', () => reject(new ApiError('aborted')));
        }),
    );
    const user = await askQuestion();

    expect(await screen.findByRole('list', { name: 'Progression' })).toHaveTextContent('Recherche dans les sources');
    expect(screen.getByText('Rédaction de la réponse')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Annuler' }));

    expect(await screen.findByText('Question annulée.')).toBeInTheDocument();
  });
});

describe('erreurs', () => {
  it('429 shows a countdown and disables Retry until the end', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    api.ask.mockRejectedValueOnce(new ApiError('rate-limit', { status: 429, retryAfterSeconds: 2 }));
    await askQuestion();

    expect(await screen.findByText('Trop de questions en peu de temps')).toBeInTheDocument();
    expect(screen.getByText('Nouvel essai possible dans 2 s.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Réessayer' })).toBeDisabled();

    await act(async () => {
      await vi.advanceTimersByTimeAsync(2100);
    });
    expect(screen.getByText('Vous pouvez réessayer.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Réessayer' })).toBeEnabled();
    vi.useRealTimers();
  });

  it('503 tells to start docker compose', async () => {
    api.ask.mockRejectedValueOnce(new ApiError('store', { status: 503 }));
    await askQuestion();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Base vectorielle injoignable');
    expect(alert).toHaveTextContent('docker compose up -d');
  });

  it('an unreachable API says so, and Retry asks again', async () => {
    api.ask.mockRejectedValueOnce(new ApiError('unreachable'));
    const user = await askQuestion();

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('API injoignable');
    expect(alert).toHaveTextContent('mvn spring-boot:run');

    await user.click(within(alert).getByRole('button', { name: 'Réessayer' }));
    expect(await screen.findByRole('heading', { level: 3, name: 'Explication' })).toBeInTheDocument();
    expect(api.ask).toHaveBeenCalledTimes(2);
  });

  it.each([
    [new ApiError('llm-error', { status: 502 }), 'Le modèle de langage a échoué'],
    [new ApiError('timeout', { status: 504 }), 'Délai dépassé'],
    [new ApiError('llm-quota', { status: 429 }), 'Quota du fournisseur épuisé'],
    [new ApiError('validation', { status: 400, fieldErrors: ['question : trop courte'] }), 'Question invalide'],
  ])('%s', async (error, title) => {
    api.ask.mockRejectedValueOnce(error);
    await askQuestion();

    expect(await screen.findByRole('alert')).toHaveTextContent(title);
  });
});

describe('inspecter la recherche et historique', () => {
  it('lists the /search passages with cosine and reranker scores', async () => {
    const user = await askQuestion();
    await screen.findByRole('heading', { level: 3, name: 'Explication' });

    await user.click(screen.getByText('Inspecter la recherche'));

    const table = await screen.findByRole('table');
    expect(api.search).toHaveBeenCalledWith('How do I build widgets?', 5, expect.any(AbortSignal));
    expect(within(table).getAllByRole('row')).toHaveLength(3);
    expect(table).toHaveTextContent('0,71');
    expect(table).toHaveTextContent('3,20');
  });

  it('keeps the questions of the session with their status', async () => {
    await askQuestion();
    const history = screen.getByRole('navigation', { name: 'Historique de la session' });

    expect(await within(history).findByText('Répondue')).toBeInTheDocument();
    expect(within(history).getByRole('button', { name: /How do I build widgets\?/ })).toHaveAttribute('aria-current', 'true');
  });
});
