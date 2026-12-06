# Frontend JavaDocAssistant

Interface React 19 + Vite 8 + TypeScript de l'assistant. Le design system est dans
[`../design-system/MASTER.md`](../design-system/MASTER.md). Les commandes et les captures sont dans le
README principal (section « Interface web »).

```bat
npm install
npm run dev          :: http://localhost:5173 (backend sur http://localhost:8080)
npm test             :: Vitest + Testing Library
npm run lint         :: vérification des types (tsc)
npm run build        :: dist/
npm run screenshots  :: docs/screenshots/ (backend en mock et npm run dev lancés)
```

- `src/api/` : seule couche qui parle à l'API (`VITE_API_URL`, délais : 90 s pour `/ask`, 15 s ailleurs,
  annulation, erreurs ProblemDetail classées en `ApiError.kind`, messages dans `errors.ts`).
- `src/state/` : `useConversation` (une question à la fois, la précédente est annulée), `useHealth`, `useTheme`,
  `useMediaQuery` (768 et 1280 px).
- `src/components/` : un composant par élément de l'interface ; styles dans `src/styles/` (jetons, base,
  composants, coloration syntaxique). Aucune couleur codée en dur hors de `tokens.css`.
