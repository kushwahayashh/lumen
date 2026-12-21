/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly TMDB_API_KEY: string
  readonly TMDB_PROXY_URL: string
  readonly LIBRARY_BASE_URL: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
