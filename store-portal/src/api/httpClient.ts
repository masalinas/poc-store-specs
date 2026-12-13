export interface ProblemDetailPayload {
  type?: string;
  title?: string;
  status?: number;
  detail?: string;
  instance?: string;
}

export class ApiProblemError extends Error {
  public readonly status: number;
  public readonly title: string;
  public readonly detail: string;
  public readonly instance?: string;
  public readonly type?: string;

  constructor(params: {
    status: number;
    title: string;
    detail: string;
    instance?: string;
    type?: string;
  }) {
    super(params.detail || params.title);
    this.name = 'ApiProblemError';
    this.status = params.status;
    this.title = params.title;
    this.detail = params.detail;
    this.instance = params.instance;
    this.type = params.type;
  }
}

export async function requestJson<T>(url: string, init?: RequestInit): Promise<T> {
  const headers = new Headers(init?.headers);
  if (init?.body !== undefined && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  if (!headers.has('Accept')) {
    headers.set('Accept', 'application/json, application/problem+json');
  }

  let response: Response;
  try {
    response = await fetch(url, { ...init, headers });
  } catch {
    throw new ApiProblemError({
      status: 0,
      title: 'Network Error',
      detail: 'Unable to reach the backend service. Verify that the server is running.',
    });
  }

  if (!response.ok) {
    throw await parseProblemError(response);
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }
  return JSON.parse(text) as T;
}

async function parseProblemError(response: Response): Promise<ApiProblemError> {
  const fallbackTitle = response.statusText || `HTTP ${response.status}`;
  const fallbackDetail = `Request failed with status ${response.status}.`;

  try {
    const contentType = response.headers.get('content-type') || '';
    const text = await response.text();
    if (text && (contentType.includes('json') || text.trim().startsWith('{'))) {
      const payload = JSON.parse(text) as ProblemDetailPayload;
      return new ApiProblemError({
        status: payload.status ?? response.status,
        title: payload.title || fallbackTitle,
        detail: payload.detail || fallbackDetail,
        instance: payload.instance,
        type: payload.type,
      });
    }
    return new ApiProblemError({
      status: response.status,
      title: fallbackTitle,
      detail: text || fallbackDetail,
    });
  } catch {
    return new ApiProblemError({
      status: response.status,
      title: fallbackTitle,
      detail: fallbackDetail,
    });
  }
}

export function buildQueryString(params: Record<string, string | number | boolean | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') {
      search.set(key, String(value));
    }
  }
  const qs = search.toString();
  return qs ? `?${qs}` : '';
}
