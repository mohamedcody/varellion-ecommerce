import {
  ApiResponse,
  Category,
  Product,
  ProductFilterParams,
  ShippingZone,
} from '@/types';
import {
  mockCategories,
  mockProducts,
} from '@/data/mockProducts';
import {
  CANONICAL_SHIPPING_ZONES,
  DEFAULT_SHIPPING_FALLBACK_FEE,
  FREE_SHIPPING_THRESHOLD,
  calculateShippingFee as calculateCanonicalShippingFee,
  getCanonicalShippingRatesConfig,
  GovernorateShippingRate,
  LiveShippingRatesInput,
  ShippingRatesConfig,
} from '@/data/shippingZones';

export type { GovernorateShippingRate, LiveShippingRatesInput, ShippingRatesConfig };

/**
 * Resolves API base URL depending on execution environment (Node.js SSR vs Browser)
 */
export function resolveApiBaseUrl(): string {
  if (typeof window === 'undefined') {
    // Server-side (Node.js runtime / Docker container)
    const internalUrl = process.env.INTERNAL_API_URL || process.env.BACKEND_URL;
    if (internalUrl) return internalUrl.replace(/\/+$/, '');

    const publicUrl =
      process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080/api';
    if (publicUrl.startsWith('http://') || publicUrl.startsWith('https://')) {
      return publicUrl.replace(/\/+$/, '');
    }
    // Fallback if publicUrl is relative (e.g. '/api')
    return 'http://localhost:8080/api';
  }

  // Client-side (Browser runtime)
  const clientUrl =
    process.env.NEXT_PUBLIC_API_URL || 'http://localhost:8080/api';
  return clientUrl.replace(/\/+$/, '');
}

export const API_BASE_URL = resolveApiBaseUrl();
const USE_MOCK = process.env.NEXT_PUBLIC_USE_MOCK_API === 'true'; // Default to false: Backend-Driven Architecture

/*
 * Standardized API Error carrying HTTP status and backend validation errors
 */

export class ApiError extends Error {
  status: number;
  errorData?: unknown;
  validationErrors?: Record<string, string>;

  constructor(
    message: string,
    status: number,
    errorData?: unknown,
    validationErrors?: Record<string, string>
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.errorData = errorData;
    this.validationErrors = validationErrors;
  }
}

/**
 * Robust Endpoint URL builder preventing duplicate or missing '/api' segments
 */
export function buildEndpointUrl(endpoint: string): string {
  const baseUrl = resolveApiBaseUrl();
  const clean = endpoint.startsWith('/') ? endpoint : `/${endpoint}`;
  if (baseUrl.endsWith('/api') && clean.startsWith('/api/')) {
    return `${baseUrl}${clean.slice(4)}`;
  }
  return `${baseUrl}${clean}`;
}

let inMemoryAccessToken: string | null = null;
let accessTokenGetter: (() => string | null) | null = null;
let onAuthExpiredCallback: (() => void) | null = null;
let tokenRefreshHandler: (() => Promise<string | null>) | null = null;

export function setAccessToken(token: string | null): void {
  inMemoryAccessToken = token;
}

export function getAccessToken(): string | null {
  return inMemoryAccessToken ?? accessTokenGetter?.() ?? null;
}

export function setAccessTokenGetter(fn: () => string | null): void {
  accessTokenGetter = fn;
}

export function setOnAuthExpired(fn: () => void): void {
  onAuthExpiredCallback = fn;
}

export function setTokenRefreshHandler(fn: () => Promise<string | null>): void {
  tokenRefreshHandler = fn;
}

export interface RequestApiOptions extends RequestInit {
  timeoutMs?: number;
  skipAuth?: boolean;
  _authRetried?: boolean;
}

interface PendingRequest {
  resolve: (value: unknown) => void;
  reject: (reason?: unknown) => void;
  endpoint: string;
  options?: RequestApiOptions;
}

function normalizeHeaders(headersInit?: HeadersInit): Record<string, string> {
  if (!headersInit) return {};
  if (typeof Headers !== 'undefined' && headersInit instanceof Headers) {
    const normalized: Record<string, string> = {};
    headersInit.forEach((value, key) => {
      normalized[key] = value;
    });
    return normalized;
  }
  if (Array.isArray(headersInit)) {
    const normalized: Record<string, string> = {};
    for (const [key, value] of headersInit) {
      normalized[key] = value;
    }
    return normalized;
  }
  return { ...(headersInit as Record<string, string>) };
}

function setAuthorizationHeader(
  headers: Record<string, string>,
  token: string
): Record<string, string> {
  for (const key of Object.keys(headers)) {
    if (key.toLowerCase() === 'authorization' && key !== 'Authorization') {
      delete headers[key];
    }
  }
  headers['Authorization'] = `Bearer ${token}`;
  return headers;
}

let isRefreshing = false;
let refreshQueue: PendingRequest[] = [];

function processQueue(error: unknown | null, newToken: string | null = null) {
  const pending = refreshQueue;
  refreshQueue = [];
  pending.forEach((req) => {
    if (error) {
      req.reject(error);
    } else {
      const replayedHeaders = normalizeHeaders(req.options?.headers);
      if (newToken) {
        setAuthorizationHeader(replayedHeaders, newToken);
      }
      requestApi(req.endpoint, { ...req.options, _authRetried: true, headers: replayedHeaders })
        .then(req.resolve)
        .catch(req.reject);
    }
  });
}

/**
 * Universal safe fetcher with credentials support for HTTP cookies and direct type T
 */
export async function requestApi<T>(
  endpoint: string,
  options?: RequestApiOptions
): Promise<T> {
  const url = buildEndpointUrl(endpoint);

  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...normalizeHeaders(options?.headers),
  };

  const token = getAccessToken();
  const hasAuthHeader = Object.keys(headers).some(
    (key) => key.toLowerCase() === 'authorization'
  );
  if (!options?.skipAuth && token && !hasAuthHeader) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  // Network timeout safety (30 seconds timeout fallback linked with caller signal)
  const controller = new AbortController();
  const timeoutMs = options?.timeoutMs ?? 30000;
  const timeoutId = setTimeout(() => controller.abort(), timeoutMs);

  let signal: AbortSignal;
  if (options?.signal) {
    if (typeof AbortSignal.any === 'function') {
      signal = AbortSignal.any([controller.signal, options.signal]);
    } else {
      options.signal.addEventListener('abort', () => controller.abort(), {
        once: true,
      });
      signal = controller.signal;
    }
  } else {
    signal = controller.signal;
  }

  let res: Response;
  try {
    const {
      signal: _callerSignal,
      timeoutMs: _timeoutMs,
      skipAuth: _skipAuth,
      _authRetried: _hasRetried,
      headers: _optionsHeaders,
      ...restOptions
    } = options || {};
    res = await fetch(url, {
      ...restOptions,
      credentials: 'include',
      headers,
      signal,
    });
  } catch (err: unknown) {
    clearTimeout(timeoutId);
    if (err instanceof Error && err.name === 'AbortError') {
      if (options?.signal?.aborted) {
        throw err;
      }
      throw new ApiError(
        'Request timeout: Server took too long to respond',
        408
      );
    }
    throw err;
  } finally {
    clearTimeout(timeoutId);
  }

  if (res.status === 401) {
    const isAuthRoute =
      endpoint.includes('/auth/login') ||
      endpoint.includes('/auth/register') ||
      endpoint.includes('/auth/refresh') ||
      endpoint.includes('/auth/logout') ||
      endpoint.includes('/auth/google');

    if (!options?.skipAuth && !options?._authRetried && !isAuthRoute) {
      if (isRefreshing) {
        return new Promise<T>((resolve, reject) => {
          refreshQueue.push({
            resolve: resolve as (val: unknown) => void,
            reject,
            endpoint,
            options,
          });
        });
      }

      isRefreshing = true;

      let freshToken: string | null = null;
      try {
        if (tokenRefreshHandler) {
          freshToken = await tokenRefreshHandler();
        } else {
          const refreshRes = await requestApi<{ accessToken: string }>(
            '/auth/refresh',
            {
              method: 'POST',
            }
          );
          freshToken = refreshRes.accessToken;
        }

        if (!freshToken) {
          throw new Error('Refresh failed to return an access token');
        }

        isRefreshing = false;
        setAccessToken(freshToken);
        processQueue(null, freshToken);
      } catch (refreshErr) {
        isRefreshing = false;
        const errorData = await res.json().catch(() => null);
        const sessionError =
          refreshErr instanceof ApiError
            ? refreshErr
            : new ApiError(
                errorData?.message || 'Authentication session expired',
                401,
                errorData
              );
        processQueue(sessionError, null);
        onAuthExpiredCallback?.();
        throw sessionError;
      }

      const replayedHeaders = setAuthorizationHeader(
        normalizeHeaders(options?.headers),
        freshToken
      );
      return await requestApi<T>(endpoint, {
        ...options,
        _authRetried: true,
        headers: replayedHeaders,
      });
    } else if (!options?.skipAuth && options?._authRetried && !isAuthRoute) {
      onAuthExpiredCallback?.();
    }
  }

  if (!res.ok) {
    const errorData = await res.json().catch(() => null);
    const message =
      errorData?.message || `API request failed with status ${res.status}`;
    throw new ApiError(
      message,
      res.status,
      errorData,
      errorData?.validationErrors
    );
  }

  if (res.status === 204) {
    return {} as T;
  }

  return await res.json();
}

/**
 * Legacy fetcher for ApiResponse<T> wrapped payloads (catalog endpoints)
 */
async function fetchApi<T>(
  endpoint: string,
  options?: RequestInit
): Promise<ApiResponse<T>> {
  try {
    return await requestApi<ApiResponse<T>>(endpoint, options);
  } catch (error) {
    if (process.env.NODE_ENV === 'development') {
      console.warn(
        `[API Client] Remote fetch to "${endpoint}" failed, falling back to mock fixtures.`,
        error
      );
    }
    throw error;
  }
}

/**
 * Maps backend ProductDto into frontend Product domain model
 */
export function mapProductDto(dto: any): Product {
  if (!dto) throw new Error('Null product DTO');
  return {
    productId: dto.productId,
    categoryId: dto.categoryId,
    category: dto.categorySlug
      ? {
          categoryId: dto.categoryId,
          slug: dto.categorySlug,
          nameAr: dto.categoryNameAr || '',
          nameEn: dto.categoryNameEn || '',
          isActive: true,
        }
      : undefined,
    slug: dto.slug || dto.sku || dto.productId,
    sku: dto.sku,
    nameAr: dto.nameAr,
    nameEn: dto.nameEn,
    descriptionAr: dto.descriptionAr || '',
    descriptionEn: dto.descriptionEn || '',
    price:
      typeof dto.price === 'number' ? dto.price : parseFloat(dto.price || '0'),
    costPrice: dto.costPrice
      ? typeof dto.costPrice === 'number'
        ? dto.costPrice
        : parseFloat(dto.costPrice)
      : undefined,
    stockQuantity: dto.stockQuantity ?? dto.availableStock ?? 0,
    reservedQuantity: dto.reservedQuantity ?? 0,
    availableStock:
      dto.availableStock !== undefined
        ? dto.availableStock
        : Math.max(0, (dto.stockQuantity ?? 0) - (dto.reservedQuantity ?? 0)),
    isActive: dto.isActive ?? true,
    isFeatured: dto.isFeatured,
    isBestSeller: dto.isBestSeller,
    images: (dto.images || []).map((img: any) => ({
      imageId: img.imageId,
      productId: dto.productId,
      imageUrl: img.imageUrl,
      isMain: !!img.isMain,
      displayOrder: img.displayOrder ?? 0,
    })),
    specifications: Array.isArray(dto.specifications)
      ? dto.specifications
          .filter(
            (spec: any) =>
              spec &&
              typeof spec.labelAr === 'string' &&
              spec.labelAr.trim().length > 0 &&
              typeof spec.valueAr === 'string' &&
              spec.valueAr.trim().length > 0
          )
          .map((spec: any) => ({
            labelAr: spec.labelAr,
            labelEn: typeof spec.labelEn === 'string' ? spec.labelEn : '',
            valueAr: spec.valueAr,
            valueEn: typeof spec.valueEn === 'string' ? spec.valueEn : '',
          }))
      : [],
    createdAt: dto.createdAt,
  };
}

/**
 * Catalog API Service Layer
 */
export const catalogService = {
  /**
   * Fetch all active categories
   */
  async getCategories(): Promise<Category[]> {
    if (USE_MOCK) {
      return [...mockCategories];
    }

    const res = await fetchApi<Category[]>('/categories');
    return res.data || [];
  },

  /**
   * Fetch products with optional filters, pagination, and sorting
   */
  async getProducts(
    params?: ProductFilterParams
  ): Promise<{ products: Product[]; total: number }> {
    if (USE_MOCK) {
      let filtered = [...mockProducts].filter((p) => p.isActive);

      if (params?.categorySlug && params.categorySlug !== 'all') {
        const cat = mockCategories.find((c) => c.slug === params.categorySlug);
        if (cat) {
          filtered = filtered.filter((p) => p.categoryId === cat.categoryId);
        }
      }

      if (params?.searchQuery) {
        const q = params.searchQuery.trim().toLowerCase();
        filtered = filtered.filter(
          (p) =>
            p.nameAr.toLowerCase().includes(q) ||
            p.nameEn.toLowerCase().includes(q) ||
            p.descriptionAr.toLowerCase().includes(q) ||
            p.sku.toLowerCase().includes(q)
        );
      }

      if (params?.isBestSeller) {
        filtered = filtered.filter((p) => p.isBestSeller);
      }

      if (params?.isFeatured) {
        filtered = filtered.filter((p) => p.isFeatured);
      }

      if (params?.minPrice !== undefined) {
        filtered = filtered.filter((p) => p.price >= params.minPrice!);
      }

      if (params?.maxPrice !== undefined) {
        filtered = filtered.filter((p) => p.price <= params.maxPrice!);
      }

      if (params?.sortBy) {
        if (params.sortBy === 'price-asc') {
          filtered.sort((a, b) => a.price - b.price);
        } else if (params.sortBy === 'price-desc') {
          filtered.sort((a, b) => b.price - a.price);
        }
      }

      return {
        products: filtered,
        total: filtered.length,
      };
    }

    const query = new URLSearchParams();
    if (params?.categorySlug && params.categorySlug !== 'all')
      query.append('category', params.categorySlug);
    if (params?.searchQuery) query.append('q', params.searchQuery.trim());
    if (params?.sortBy) query.append('sort', params.sortBy);
    if (params?.inStockOnly) query.append('inStock', 'true');
    if (params?.page !== undefined)
      query.append('page', params.page.toString());
    if (params?.limit !== undefined)
      query.append('limit', params.limit.toString());

    const res = await fetchApi<{
      products: any[];
      totalElements: number;
      totalPages: number;
      currentPage: number;
      pageSize: number;
    }>(`/products${query.toString() ? `?${query.toString()}` : ''}`);

    const data = res.data;
    return {
      products: (data.products || []).map(mapProductDto),
      total: data.totalElements ?? data.products?.length ?? 0,
    };
  },

  /**
   * Fetch single product by slug or SKU or UUID
   */
  async getProductBySlug(slug: string): Promise<Product | null> {
    let cleanSlug = '';
    try {
      cleanSlug = decodeURIComponent(slug || '').trim();
    } catch (error) {
      if (error instanceof URIError) {
        return null;
      }
      throw error;
    }
    if (!cleanSlug) return null;

    if (USE_MOCK) {
      const product = mockProducts.find(
        (p) =>
          p.slug.toLowerCase() === cleanSlug.toLowerCase() ||
          p.sku.toLowerCase() === cleanSlug.toLowerCase() ||
          p.productId.toLowerCase() === cleanSlug.toLowerCase()
      );
      return product ? { ...product } : null;
    }

    // Check alias match from mockProducts catalog fixtures to maintain backwards-compatibility
    const aliasMatch = mockProducts.find(
      (m) => m.slug.toLowerCase() === cleanSlug.toLowerCase()
    );
    const resolvedIdentifier = aliasMatch ? aliasMatch.sku : cleanSlug;

    try {
      const res = await fetchApi<any>(
        `/products/${encodeURIComponent(resolvedIdentifier)}`
      );
      return res.data ? mapProductDto(res.data) : null;
    } catch (error) {
      if (error instanceof ApiError && error.status === 404) {
        return null;
      }
      throw error;
    }
  },

  /**
   * Fetch best-selling products for showcase
   */
  async getBestSellers(limit: number = 4): Promise<Product[]> {
    if (USE_MOCK) {
      const best = mockProducts.filter((p) => p.isBestSeller && p.isActive);
      return best.slice(0, limit);
    }

    const res = await fetchApi<any[]>(`/products/best-sellers?limit=${limit}`);
    return (res.data || []).map(mapProductDto);
  },

  /**
   * Fetch featured products for showcase
   */
  async getFeaturedProducts(limit: number = 4): Promise<Product[]> {
    const res = await this.getProducts({ isFeatured: true, limit });
    return res.products.slice(0, limit);
  },

  /**
   * Fetch authoritative shipping configuration (zones, 27 governorates, threshold) from GET /api/shipping-rates
   */
  async getShippingRatesConfig(): Promise<ShippingRatesConfig> {
    if (USE_MOCK) {
      return getCanonicalShippingRatesConfig();
    }

    const res = await requestApi<
      ApiResponse<ShippingRatesConfig> | ShippingRatesConfig
    >('/shipping-rates', { skipAuth: true });
    const payload =
      res && typeof res === 'object' && 'data' in res ? (res.data as any) : (res as any);

    const zones: ShippingZone[] = Array.isArray(payload?.zones)
      ? payload.zones.map((zone: any) => ({
          zoneId: String(zone.zoneId ?? ''),
          zoneNameAr: String(zone.zoneNameAr ?? ''),
          zoneNameEn: String(zone.zoneNameEn ?? ''),
          governorates: Array.isArray(zone.governorates) ? zone.governorates : [],
          fee: typeof zone.fee === 'number' ? zone.fee : parseFloat(String(zone.fee ?? DEFAULT_SHIPPING_FALLBACK_FEE)),
          estimatedDeliveryAr: String(zone.estimatedDeliveryAr ?? '2 - 3 أيام عمل'),
        }))
      : CANONICAL_SHIPPING_ZONES.map((z) => ({ ...z, governorates: [...z.governorates] }));

    const governorates: GovernorateShippingRate[] = Array.isArray(payload?.governorates)
      ? payload.governorates.map((gov: any) => ({
          governorateAr: String(gov.governorateAr ?? ''),
          governorateEn: String(gov.governorateEn ?? ''),
          zoneId: String(gov.zoneId ?? ''),
          fee: typeof gov.fee === 'number' ? gov.fee : parseFloat(String(gov.fee ?? DEFAULT_SHIPPING_FALLBACK_FEE)),
          estimatedDeliveryAr: String(gov.estimatedDeliveryAr ?? '2 - 3 أيام عمل'),
          estimatedDeliveryEn: String(gov.estimatedDeliveryEn ?? '2 - 3 business days'),
        }))
      : [];

    return {
      currency: typeof payload?.currency === 'string' ? payload.currency : 'EGP',
      freeShippingThreshold:
        typeof payload?.freeShippingThreshold === 'number'
          ? payload.freeShippingThreshold
          : FREE_SHIPPING_THRESHOLD,
      defaultFallbackFee:
        typeof payload?.defaultFallbackFee === 'number'
          ? payload.defaultFallbackFee
          : DEFAULT_SHIPPING_FALLBACK_FEE,
      zones,
      governorates,
    };
  },

  /**
   * Fetch Egyptian shipping zones and fees from authoritative backend endpoint GET /api/shipping-rates
   */
  async getShippingZones(): Promise<ShippingZone[]> {
    if (USE_MOCK) {
      return CANONICAL_SHIPPING_ZONES.map((z) => ({
        ...z,
        governorates: [...z.governorates],
      }));
    }

    const res = await requestApi<
      ApiResponse<ShippingRatesConfig | ShippingZone[]> | ShippingRatesConfig | ShippingZone[]
    >('/shipping-rates', { skipAuth: true });
    const payload =
      res && typeof res === 'object' && 'data' in res ? res.data : res;

    const rawZones = Array.isArray(payload)
      ? payload
      : payload && typeof payload === 'object' && Array.isArray((payload as any).zones)
        ? (payload as any).zones
        : [];

    return rawZones.map((zone: any) => ({
      zoneId: String(zone.zoneId ?? ''),
      zoneNameAr: String(zone.zoneNameAr ?? ''),
      zoneNameEn: String(zone.zoneNameEn ?? ''),
      governorates: Array.isArray(zone.governorates) ? zone.governorates : [],
      fee:
        typeof zone.fee === 'number'
          ? zone.fee
          : parseFloat(String(zone.fee ?? DEFAULT_SHIPPING_FALLBACK_FEE)),
      estimatedDeliveryAr: String(zone.estimatedDeliveryAr ?? '2 - 3 أيام عمل'),
    }));
  },

  /**
   * Calculate shipping fee by governorate, optionally using fetched live rates and subtotal
   */
  calculateShippingFee(
    governorate: string,
    liveRatesOrSubtotal?: LiveShippingRatesInput | number,
    maybeLiveRates?: LiveShippingRatesInput
  ): number {
    const subtotal = typeof liveRatesOrSubtotal === 'number' ? liveRatesOrSubtotal : 0;
    const liveRates =
      typeof liveRatesOrSubtotal === 'number' ? maybeLiveRates : liveRatesOrSubtotal;
    const trimmed = (governorate || '').trim();

    if (!trimmed) {
      return subtotal >= FREE_SHIPPING_THRESHOLD && subtotal > 0
        ? 0
        : DEFAULT_SHIPPING_FALLBACK_FEE;
    }

    return calculateCanonicalShippingFee(trimmed, subtotal, liveRates).fee;
  },
};

export const apiService = catalogService;
