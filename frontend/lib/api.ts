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

export interface ProviderOwnProfile {
  id: string;
  businessName: string;
  description: string | null;
  phone: string | null;
  city: string;
  addressLine: string | null;
  latitude: number | null;
  longitude: number | null;
  status: string;
  isListable: boolean;
  verified: boolean;
  createdAt: string;
}

export interface ProviderPublicProfile {
  id: string;
  businessName: string;
  description: string | null;
  city: string;
  addressLine: string | null;
  latitude: number | null;
  longitude: number | null;
  verified: boolean;
  createdAt: string;
  postCount: number;
  totalStars: number;
}

export type PostUnit = 'PIECE' | 'KG';

export interface PostServiceItem {
  serviceCode: string | null;
  label: string;
  price: number;
  currency: string;
  unit: PostUnit;
}

export interface PostImage {
  id: string;
  url: string;
  contentType: string;
  byteSize: number;
}

export interface ProviderPost {
  id: string;
  providerId: string;
  providerBusinessName: string;
  providerCity: string;
  providerAddressLine: string | null;
  providerVerified: boolean;
  title: string;
  bio: string;
  locationLabel: string;
  pickup: boolean;
  services: PostServiceItem[];
  images: PostImage[];
  starCount: number;
  commentCount: number;
  starredByMe: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PostComment {
  id: string;
  postId: string;
  authorUserId: string;
  authorName: string;
  authorRole: string;
  body: string;
  createdAt: string;
  canDelete: boolean;
}

export interface FeedResult {
  posts: ProviderPost[];
  hasMore: boolean;
}

export interface StarResult {
  starred: boolean;
  starCount: number;
}

export interface PostServiceInput {
  serviceCode: string | null;
  label: string;
  price: number;
  currency: string;
  unit: PostUnit;
}

export interface PostWritePayload {
  title: string;
  bio: string;
  locationLabel: string;
  pickup: boolean;
  services: PostServiceInput[];
  keepImageIds?: string[];
}

export type RequestStatus = 'OPEN' | 'QUOTED' | 'ACCEPTED' | 'EXPIRED' | 'CANCELLED';
export type QuoteStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'WITHDRAWN';

export interface ClientRequest {
  id: string;
  serviceCode: string;
  itemCount: number;
  unit: PostUnit;
  budgetPrice: number;
  budgetCurrency: string;
  pickupLocation: string;
  pickupLatitude: number | null;
  pickupLongitude: number | null;
  readyBy: string | null;
  status: RequestStatus;
  createdAt: string;
  updatedAt: string;
  distanceKm: number | null;
  quoteCount: number;
  quotes: ProviderQuote[];
}

export interface ProviderQuote {
  id: string;
  providerId: string;
  providerBusinessName: string;
  providerCity: string;
  providerVerified: boolean;
  quotedPrice: number;
  quotedCurrency: string;
  deliveryPrice: number;
  deliveryCurrency: string;
  note: string | null;
  status: QuoteStatus;
  createdAt: string;
}

export interface ClientRequestWritePayload {
  serviceCode: string;
  itemCount: number;
  unit: PostUnit;
  budgetPrice: number;
  budgetCurrency: string;
  pickupLocation: string;
  pickupLatitude: number | null;
  pickupLongitude: number | null;
  readyBy: string | null;
}

export interface ProviderQuotePayload {
  quotedPrice: number;
  quotedCurrency: string;
  note?: string;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';
  body?: unknown;
  token?: string | null;
}

async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' };
  const formData =
    typeof FormData !== 'undefined' && options.body instanceof FormData
      ? (options.body as FormData)
      : null;
  if (options.body !== undefined && !formData) {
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
      body:
        options.body === undefined
          ? undefined
          : formData
            ? formData
            : JSON.stringify(options.body),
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

  publicProfile: (providerId: string, token?: string | null) =>
    request<ProviderPublicProfile>(`/api/providers/${providerId}`, { token }),

  providerPosts: (providerId: string, token?: string | null) =>
    request<ProviderPost[]>(`/api/providers/${providerId}/posts`, { token }),

  myProfile: (token: string) => request<ProviderOwnProfile>('/api/provider/profile', { token }),

  myPosts: (token: string) => request<ProviderPost[]>('/api/provider/posts', { token }),

  createPost: (token: string, payload: PostWritePayload, photos: File[]) =>
    request<ProviderPost>('/api/provider/posts', {
      method: 'POST',
      token,
      body: buildPostFormData(payload, photos),
    }),

  updatePost: (token: string, postId: string, payload: PostWritePayload, photos: File[]) =>
    request<ProviderPost>(`/api/provider/posts/${postId}`, {
      method: 'PUT',
      token,
      body: buildPostFormData(payload, photos),
    }),

  deletePost: (token: string, postId: string) =>
    request<void>(`/api/provider/posts/${postId}`, { method: 'DELETE', token }),
};

function buildPostFormData(payload: PostWritePayload, photos: File[]): FormData {
  const form = new FormData();
  form.append(
    'post',
    new Blob([JSON.stringify(payload)], { type: 'application/json' }),
  );
  for (const photo of photos) {
    form.append('photos', photo, photo.name);
  }
  return form;
}

export const feedApi = {
  list: (token?: string | null, limit = 12, offset = 0) => {
    const query = new URLSearchParams();
    query.set('limit', String(limit));
    query.set('offset', String(offset));
    return request<FeedResult>(`/api/feed?${query.toString()}`, { token });
  },
};

export const postApi = {
  comments: (postId: string, token?: string | null) =>
    request<PostComment[]>(`/api/posts/${postId}/comments`, { token }),

  addComment: (postId: string, body: string, token: string) =>
    request<PostComment>(`/api/posts/${postId}/comments`, {
      method: 'POST',
      token,
      body: { body },
    }),

  deleteComment: (postId: string, commentId: string, token: string) =>
    request<void>(`/api/posts/${postId}/comments/${commentId}`, {
      method: 'DELETE',
      token,
    }),

  star: (postId: string, token: string) =>
    request<StarResult>(`/api/posts/${postId}/star`, { method: 'PUT', token }),

  unstar: (postId: string, token: string) =>
    request<StarResult>(`/api/posts/${postId}/star`, { method: 'DELETE', token }),
};

export const requestApi = {
  create: (token: string, payload: ClientRequestWritePayload) =>
    request<ClientRequest>('/api/requests', {
      method: 'POST',
      token,
      body: payload,
    }),

  myRequests: (token: string) =>
    request<ClientRequest[]>('/api/requests', { token }),

  get: (requestId: string, token?: string | null) =>
    request<ClientRequest>(`/api/requests/${requestId}`, { token }),

  acceptQuote: (requestId: string, quoteId: string, token: string) =>
    request<ClientRequest>(`/api/requests/${requestId}/quotes/${quoteId}/accept`, {
      method: 'POST',
      token,
    }),

  declineQuote: (requestId: string, quoteId: string, token: string) =>
    request<ClientRequest>(`/api/requests/${requestId}/quotes/${quoteId}/decline`, {
      method: 'POST',
      token,
    }),
};

export const providerQuoteApi = {
  nearby: (token: string, lat?: number, lng?: number, limit = 10, offset = 0) => {
    const query = new URLSearchParams();
    if (lat !== undefined && lng !== undefined) {
      query.set('lat', String(lat));
      query.set('lng', String(lng));
    }
    query.set('limit', String(limit));
    query.set('offset', String(offset));
    return request<ClientRequest[]>(`/api/provider/requests?${query.toString()}`, { token });
  },

  quote: (requestId: string, payload: ProviderQuotePayload, token: string) =>
    request<ClientRequest>(`/api/provider/requests/${requestId}/quote`, {
      method: 'POST',
      token,
      body: payload,
    }),
};
