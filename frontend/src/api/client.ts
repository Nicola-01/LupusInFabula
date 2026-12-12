export class ApiError extends Error {
  // no parameter properties: tsconfig has erasableSyntaxOnly
  status: number;
  errors?: Record<string, string>;
  constructor(status: number, message: string, errors?: Record<string, string>) {
    super(message);
    this.status = status;
    this.errors = errors;
  }
}
const xsrf = () => document.cookie.match(/(?:^|; )XSRF-TOKEN=([^;]*)/)?.[1];
async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  // the backend sets the XSRF-TOKEN cookie on any GET: get one before the first write
  if (method !== "GET" && !xsrf()) await fetch("/game/live");
  const headers: Record<string, string> = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const token = xsrf();
  if (method !== "GET" && token) headers["X-XSRF-TOKEN"] = decodeURIComponent(token);
  const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
  if (!res.ok) {
    const p = await res.json().catch(() => ({}));
    throw new ApiError(res.status, p.detail ?? p.title ?? res.statusText, p.errors);
  }
  const text = await res.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
export const api = {
  get: <T>(path: string) => request<T>("GET", path),
  post: <T>(path: string, body?: unknown) => request<T>("POST", path, body),
  put: <T>(path: string, body?: unknown) => request<T>("PUT", path, body),
  del: <T>(path: string, body?: unknown) => request<T>("DELETE", path, body),
};
