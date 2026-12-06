/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** Adresse de l'API REST, sans barre finale (défaut : http://localhost:8080). */
  readonly VITE_API_URL?: string;
}

interface ImportMeta {
  readonly env: ImportMetaEnv;
}
