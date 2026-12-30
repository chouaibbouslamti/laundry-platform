export const API_BASE_URL = (
  process.env.NEXT_PUBLIC_API_URL ?? 'http://localhost:8080'
).replace(/\/+$/, '');

export type RegisterableRole = 'CUSTOMER' | 'PROVIDER';

export interface AuthUser {
  userId: string;
  email: string;
  phone: string | null;
  displayName: string;
  roles: string[];
}

export interface AuthResponse extends AuthUser {
  sessionToken: string;
}

export interface RegisterAddress {
  label?: string;
  line1: string;
  line2?: string;
  district?: string;
  city: string;
  postalCode?: string;
  countryCode?: string;
}

export interface RegisterPayload {
  email: string;
  password: string;
  phone: string;
  displayName: string;
  role: RegisterableRole;
  businessName?: string;
  latitude?: number;
  longitude?: number;
  address: RegisterAddress;
}

export interface ProviderServiceSummary {
  code: string;
  name: string;
  startingPrice: number;
  currency: string;
}

export interface ProviderSummary {
  id: string;
  businessName: string;
  description: string | null;
  city: string;
  addressLine: string | null;
  latitude: number | null;
  longitude: number | null;
  distanceKm: number | null;
  services: ProviderServiceSummary[];
  startingPrice: number | null;
  currency: string | null;
}

export interface ProviderSearchParams {
  city?: string;
  lat?: number;
  lng?: number;
  radiusKm?: number;
}

export class ApiError extends Error {
  readonly status: number;

  constructor(message: string, status: number) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  token?: string | null;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (options.token) {
    headers.Authorization = `Bearer ${options.token}`;
  }

  let response: Response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      cache: 'no-store',
    });
  } catch {
    throw new ApiError(
      `Cannot reach the server at ${API_BASE_URL}. Make sure the backend is running.`,
      0,
    );
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  let data: unknown = null;
  if (text) {
    try {
      data = JSON.parse(text);
    } catch {
      data = null;
    }
  }

  if (!response.ok) {
    const message =
      data &&
      typeof data === 'object' &&
      'error' in data &&
      typeof (data as { error: unknown }).error === 'string'
        ? (data as { error: string }).error
        : `Request failed with status ${response.status}`;
    throw new ApiError(message, response.status);
  }

  return data as T;
}

export const authApi = {
  login: (email: string, password: string) =>
    request<AuthResponse>('/api/auth/login', {
      method: 'POST',
      body: { email, password },
    }),

  register: (payload: RegisterPayload) =>
    request<AuthResponse>('/api/auth/register', {
      method: 'POST',
      body: payload,
    }),

  me: (token: string) => request<AuthUser>('/api/auth/me', { token }),

  logout: (token: string) =>
    request<void>('/api/auth/logout', { method: 'POST', token }),
};

export const providerApi = {
  search: (params: ProviderSearchParams = {}) => {
    const query = new URLSearchParams();
    if (params.city) {
      query.set('city', params.city);
    }
    if (params.lat !== undefined && params.lng !== undefined) {
      query.set('lat', String(params.lat));
      query.set('lng', String(params.lng));
    }
    if (params.radiusKm !== undefined) {
      query.set('radiusKm', String(params.radiusKm));
    }
    const search = query.toString();
    return request<ProviderSummary[]>(`/api/providers${search ? `?${search}` : ''}`);
  },

  cities: () => request<string[]>('/api/providers/cities'),
};
