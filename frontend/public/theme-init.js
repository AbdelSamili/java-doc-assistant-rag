// Thème appliqué avant le rendu pour éviter un flash de la mauvaise couleur (même clé que src/state/useTheme.ts).
// Fichier séparé et non un script inline : la politique de sécurité du contenu (nginx.conf) interdit l'inline.
(function () {
  try {
    var param = new URLSearchParams(location.search).get('theme');
    var saved = localStorage.getItem('jda-theme');
    var choice = param === 'light' || param === 'dark' ? param : saved || 'system';
    var dark = choice === 'dark' || (choice === 'system' && matchMedia('(prefers-color-scheme: dark)').matches);
    document.documentElement.dataset.theme = dark ? 'dark' : 'light';
  } catch (e) {
    document.documentElement.dataset.theme = 'light';
  }
})();
