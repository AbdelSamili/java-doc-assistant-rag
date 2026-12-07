# Design System — JavaDocAssistant (MASTER)

> Source de vérité de l'interface (`frontend/`). Une page qui s'en écarte le dit dans
> `design-system/pages/<page>.md`, qui prime alors sur ce fichier.

**Produit :** assistant technique pour développeurs Java, outil de travail (pas une landing page).
**Généré avec :** skill ui-ux-pro-max 2.6.2 (`--design-system --persist`, catégorie « Developer Tool / IDE »),
puis réécrit : la proposition brute du skill (« Exaggerated Minimalism » avec une typographie géante et un
accent vert) ne convient pas à un outil de lecture dense.
**Réglages :** variance 3/10 (sobre) · mouvement 2/10 (discret) · densité 6/10 (standard).

## Interdits
- Pas de dégradé (violet ou autre), pas d'effet de lueur, pas de néon.
- Pas d'emoji dans les libellés ni comme icône : icônes SVG `lucide-react` seulement.
- Pas de cartes partout : hiérarchie par la typographie, l'espacement et des filets de 1 px.
- Pas de couleur codée en dur dans un composant : uniquement les jetons ci-dessous.
- Pas de texte courant en dessous de 14 px, pas de couleur comme seul porteur d'information.

## Ce que le skill a donné, et ce que j'en retiens
- Palettes « Knowledge Base/Documentation » (gris neutre + bleu lien) et « Developer Tool/IDE » (ardoise sombre).
  Je retiens une base ardoise neutre et **un seul accent bleu**, sans accent vert : le vert reste réservé au succès
  (copie réussie, santé).
- Polices « Developer Mono » : **IBM Plex Sans** pour l'interface, **JetBrains Mono** pour le code et les chiffres
  techniques. Polices auto-hébergées avec `@fontsource` (pas de Google Fonts au chargement), `font-display: swap`,
  sous-ensemble **latin** seulement (`@fontsource/<police>/latin-<graisse>.css` : couvre le français).
- Styles « Dark Mode OLED » et « Cyberpunk » écartés (lueurs, néons). Style retenu : **plat, centré sur le
  contenu, à la manière des docs techniques** : surfaces séparées par des filets de 1 px et non par des ombres, une
  seule élévation (pour le panneau mobile), pas de dégradé, pas d'effet de lueur, pas d'emoji, des cartes seulement
  là où elles ont un sens (une source = un élément de liste, pas une carte).
- Réglages : variance 3 (sobre), mouvement 2 (micro-interactions seulement), densité 6 (standard).

## Couleurs (jetons sémantiques, aucun hex dans les composants)
| Jeton | Clair | Sombre | Usage |
|---|---|---|---|
| `--bg` | `#FFFFFF` | `#0F1419` | fond de la conversation |
| `--bg-subtle` | `#F6F8FA` | `#151B23` | barres latérales, en-tête, blocs de code (clair) |
| `--bg-muted` | `#EEF1F4` | `#1C232D` | survol, puces, squelette |
| `--border` | `#D8DEE4` | `#2D3540` | filets, champs |
| `--border-strong` | `#AFB8C1` | `#454F5C` | champ au focus, séparateurs forts |
| `--text` | `#1F2328` | `#E6EDF3` | texte principal (14,8:1 et 14,2:1) |
| `--text-muted` | `#59636E` | `#9AA5B1` | métadonnées (≥ 4,6:1 dans les deux thèmes) |
| `--accent` | `#0B5CD5` | `#58A6FF` | liens, bouton principal, références [n], focus |
| `--accent-fg` | `#FFFFFF` | `#0F1419` | texte sur l'accent |
| `--accent-subtle` | `#E7F0FD` | `#13263F` | source mise en évidence, référence active |
| `--success` | `#1A7F37` | `#3FB950` | API joignable, « Copié » |
| `--warning` | `#9A6700` | `#D29922` | bandeau PARTIAL, mode mock |
| `--warning-subtle` | `#FFF8E5` | `#2B2111` | fond du bandeau PARTIAL |
| `--danger` | `#CF222E` | `#F85149` | erreurs |
| `--danger-subtle` | `#FFEBE9` | `#2D1517` | fond des erreurs |
| `--focus-ring` | `#0B5CD5` | `#58A6FF` | contour de 2 px, décalé de 2 px |

Les couleurs fonctionnelles sont toujours accompagnées d'une icône et d'un texte (jamais la couleur seule).
Chaque paire texte/fond est vérifiée à 4,5:1 (AA), par un petit test Vitest qui calcule les contrastes des jetons.

## Coloration syntaxique (assortie aux thèmes, inspirée de GitHub clair et sombre)
| Classe highlight.js | Clair | Sombre |
|---|---|---|
| mot-clé (`hljs-keyword`, `built_in`) | `#CF222E` | `#FF7B72` |
| type / classe (`hljs-title.class_`, `type`) | `#953800` | `#FFA657` |
| méthode (`hljs-title.function_`) | `#6639BA` | `#D2A8FF` |
| chaîne (`hljs-string`) | `#0A3069` | `#A5D6FF` |
| nombre, littéral (`hljs-number`, `literal`) | `#0550AE` | `#79C0FF` |
| annotation (`hljs-meta`) | `#116329` | `#7EE787` |
| commentaire (`hljs-comment`) | `#59636E` (italique) | `#8B949E` (italique) |
| fond du bloc / numéros de ligne | `#F6F8FA` / `#656D76` | `#151B23` / `#7D8590` |

## Typographie
- Interface : IBM Plex Sans 400 / 500 / 600 ; code : JetBrains Mono 400 / 500. Corps 16 px (15 px dans les barres
  latérales), interligne 1,6 ; code 14 px, interligne 1,55.
- Échelle : 12 (métadonnées, jamais pour du texte courant) · 14 · 16 · 18 (titres de bloc) · 22 (titre d'état
  vide) · 28 (titre principal de l'état vide, une seule fois).
- Graisses : 600 pour les titres, 500 pour les libellés et boutons, 400 pour le texte. Chiffres tabulaires
  (`font-variant-numeric: tabular-nums`) pour les scores, temps et tokens.
- Largeur de lecture de la conversation : 72 caractères au plus (`max-width: 46rem`).

## Espacements, formes, couches
- Grille de 4 px : `--space-1..8` = 4, 8, 12, 16, 24, 32, 48, 64.
- Rayons : 6 px (boutons, champs, code), 8 px (panneau mobile) ; jamais de rayon « pilule » sauf sur les puces.
- Ombre : une seule, `--shadow-overlay`, pour le panneau mobile et les menus.
- z-index : contenu 0, en-tête collant 10, fond assombri 40 (50 % noir), panneau 50, notifications 60.
- Points de rupture : < 768 (une colonne), 768-1279 (conversation + sources ; historique dans un tiroir),
  ≥ 1280 (trois zones : historique 260 px · conversation fluide · sources 360 px).

## Mouvement
- 150 ms (survol, focus), 200 ms (ouverture du panneau, en `transform`), 1,2 s de pulsation pour le squelette.
- Avec `prefers-reduced-motion: reduce` : aucune transition, squelette fixe, défilement instantané.

## Icônes
- `lucide-react`, trait de 1,75 px, 16 px dans le texte et 20 px dans les boutons d'icône (zone cliquable de 36 px
  sur ordinateur, 44 px sur mobile), toujours avec `aria-label` ou un texte visible.

## Règles UX retenues (skill, priorités 1 à 8)
- Lien d'évitement « Aller à la question », ordre de tabulation égal à l'ordre visuel, focus toujours visible.
- `aria-live="polite"` pour les étapes du chargement et l'arrivée d'une réponse ; `role="alert"` pour les erreurs.
- Champ avec libellé visible (masqué visuellement seulement s'il est redondant), aide sous le champ
  (« Entrée pour envoyer · Maj+Entrée pour une nouvelle ligne »), compteur relié par `aria-describedby`.
- Bouton désactivé = `disabled` + opacité 0,45 + curseur interdit ; le bouton principal désactivé passe en neutre
  (`--bg-muted`, `--text-muted`, filet `--border`, opacité 1) : un accent délavé ressemble à un bouton cassé.
- Chaque erreur dit la cause et l'action (réessayer, attendre N s, `docker compose up -d`).
- Squelette au-delà de 300 ms ; pas de saut de mise en page (place réservée).
- Pas de défilement horizontal à 375 px (le code défile dans son propre bloc).

## Maquette (≥ 1280 px)
```
┌──────────────────────────────────────────────────────────────────────────────────────────────┐
│ [JD] JavaDoc Assistant  ● API · pgvector · 4 318 chunks · groq/gpt-oss-120b   [MOCK]  ◐ Thème │
├──────────────┬────────────────────────────────────────────────────┬──────────────────────────┤
│ Historique   │  How do I use a builder?                    09:41  │ Sources (3)              │
│ ───────────  │  ─────────────────────────────────────────────────  │ ───────────────────────  │
│ ▸ How do I   │  Explication                                        │ [1] Livre                │
│   use a bu…  │  A builder gathers optional settings [1] …          │ Effective Java           │
│   Partielle  │                                                     │ 2 · Item 2: Consider a … │
│ ▸ What is a  │  Bonne pratique                                     │ p. 10-12 · score 0,71    │
│   record?    │  ▌ Item 2 … préférer un builder quand [1][2]        │ « A builder collects …»  │
│              │                                                     │ ───────────────────────  │
│ [Nouvelle    │  Exemple de code                       [Copier]     │ [2] Documentation offic. │
│  question]   │  ┌───────────────────────────────────────────────┐  │ Records · Creating …     │
│              │  │ 1  public final class Pizza {                 │  │ dev.java ↗ · score 0,64  │
│              │  │ 2      private final int size;                │  │                          │
│              │  └───────────────────────────────────────────────┘  │                          │
│              │  Erreurs à éviter                                   │ ▸ Inspecter la recherche │
│              │  • Ne pas l'utiliser pour deux champs [1]           │   (passages /search,     │
│              │                                                     │    cosinus + reranker)   │
│              │  Sources : [1] Effective Java … [2] dev.java …      │                          │
│              │  recherche 120 ms · LLM 2,1 s · 1 830 tokens  [Copier en Markdown]             │
│              │ ┌─────────────────────────────────────────────────┐ │                          │
│              │ │ Posez une question sur Java…                    │ │                          │
│              │ │                                     42/500 [▶]  │ │                          │
│              │ └─────────────────────────────────────────────────┘ │                          │
└──────────────┴────────────────────────────────────────────────────┴──────────────────────────┘
```
- **768-1279 px** : l'historique passe dans un tiroir (bouton « Historique » dans l'en-tête), sources à droite (320 px).
- **< 768 px** : une colonne : en-tête compact (indicateur de santé réduit à une pastille + libellé, détail au
  clic), conversation, saisie collée en bas ; les sources s'ouvrent dans un panneau en bas d'écran (bouton
  « Sources (3) » sous chaque réponse ; un clic sur [n] ouvre le panneau sur la source) ; historique dans un tiroir.
- **Marque** : « JD » dessiné comme une touche `<kbd>` (filet `--border-strong`, bas de 2 px, JetBrains Mono 12 px),
  puis « JavaDoc » (600) et « Assistant » (500, `--text-muted`) ; sous 420 px, la touche seule. Pas d'aplat d'accent.
- **Indicateur de santé** : en mock, le résumé n'affiche pas le fournisseur (le badge « Mode démo » le dit déjà) ;
  le détail au clic le donne toujours.
- **État vide** : titre « Posez une question sur Java », une phrase (« Réponses tirées de livres de référence, du
  Google Java Style Guide et de dev.java, avec la bonne pratique, un exemple et les sources citées »), puis 5
  suggestions en liste (pas en cartes), chacune avec son type : Concept · Design pattern · Effective Java · Clean
  Code · Style guide.
  Tant qu'aucune question n'est posée : pas de panneau des sources ; l'historique reste en place (≥ 1280 px), sur
  `--bg`, avec une seule ligne discrète « Aucune question pour l'instant » (le bouton « Nouvelle question » apparaît
  avec la première question). À partir de 768 px, l'accueil et le champ forment un bloc centré verticalement (centré
  dans la fenêtre à ≥ 1280 px) ; sous 768 px, le champ reste collé en bas. La première question fait passer à la mise
  en page conversation (trois zones).
- Les blocs de réponse sont des sections titrées (h3) séparées par l'espacement ; seule la « Bonne pratique » a
  un filet d'accent à gauche ; le code est le seul bloc encadré.
