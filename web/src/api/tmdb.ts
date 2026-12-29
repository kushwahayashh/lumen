/**
 * TMDB data layer. Read-only, browser-side fetch with the v3 API key.
 */

const API_KEY = import.meta.env.TMDB_API_KEY ?? ''
const BASE = 'https://api.themoviedb.org/3'
const PROXY = import.meta.env.TMDB_PROXY_URL ?? ''

export const IMG = {
  poster: (path: string | null) =>
    path ? `https://image.tmdb.org/t/p/w342${path}` : '',
  backdrop: (path: string | null) =>
    path ? `https://image.tmdb.org/t/p/w1280${path}` : '',
}

export type Media = {
  id: number
  title: string
  posterPath: string | null
  backdropPath: string | null
  overview: string
  rating: number
  year: string
  mediaType: 'movie' | 'tv'
}

type TmdbItem = {
  id: number
  title?: string
  name?: string
  poster_path: string | null
  backdrop_path: string | null
  overview: string
  vote_average: number
  release_date?: string
  first_air_date?: string
  media_type?: string
}

function normalize(item: TmdbItem, fallbackType: 'movie' | 'tv'): Media {
  const date = item.release_date || item.first_air_date || ''
  const type = (item.media_type === 'tv' || item.media_type === 'movie'
    ? item.media_type
    : fallbackType) as 'movie' | 'tv'
  return {
    id: item.id,
    title: item.title || item.name || 'Untitled',
    posterPath: item.poster_path,
    backdropPath: item.backdrop_path,
    overview: item.overview,
    rating: Math.round(item.vote_average * 10) / 10,
    year: date ? date.slice(0, 4) : '',
    mediaType: type,
  }
}

async function get(path: string): Promise<TmdbItem[]> {
  const sep = path.includes('?') ? '&' : '?'
  const targetUrl = `${BASE}${path}${sep}api_key=${API_KEY}`
  const requestUrl = PROXY
    ? `${PROXY}${encodeURIComponent(targetUrl)}`
    : targetUrl
  const res = await fetch(requestUrl)
  if (!res.ok) throw new Error(`TMDB ${res.status} on ${path}`)
  const json = await res.json()
  return json.results ?? []
}

export type Rail = { title: string; items: Media[] }

export async function fetchHomeRails(): Promise<Rail[]> {
  const specs: Array<{ title: string; endpoint: string }> = [
    { title: 'Trending This Week', endpoint: '/trending/all/week' },
    { title: 'Popular Movies', endpoint: '/movie/popular' },
    { title: 'Top Rated', endpoint: '/movie/top_rated' },
    { title: 'Coming Soon', endpoint: '/movie/upcoming' },
  ]

  const settled = await Promise.allSettled(specs.map((s) => get(s.endpoint)))
  const rails: Rail[] = []
  let firstError: unknown = null

  settled.forEach((result, idx) => {
    if (result.status === 'fulfilled') {
      rails.push({
        title: specs[idx].title,
        items: result.value.map((i) => normalize(i, 'movie')),
      })
    } else {
      console.error(`TMDB rail '${specs[idx].title}' failed:`, result.reason)
      if (firstError === null) firstError = result.reason
    }
  })

  if (rails.length === 0) {
    throw firstError ?? new Error('Failed to fetch TMDB rails')
  }
  return rails
}
