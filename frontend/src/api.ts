import { useEffect, useState } from 'react'

export interface Product {
  id: number
  name: string
  description: string
  brand: string
  category: string
  price: number
  rating: number
  inStock: boolean
  tags: string[]
  createdAt: string
  updatedAt: string
}

// null means "left empty"; the API then reports the field as required.
export interface ProductInput {
  name: string
  description: string
  brand: string
  category: string
  price: number | null
  rating: number | null
  inStock: boolean
  tags: string[]
}

export interface ProductPage {
  items: Product[]
  page: number
  size: number
  totalItems: number
  totalPages: number
  // Search only: the spelling used when the original text found nothing.
  correctedQuery?: string | null
  // Search only: no product had every word, so these match some of them.
  partialMatch?: boolean
  facets?: { categories: FacetCount[]; brands: FacetCount[] }
  highlights?: Record<string, { name: TextPart[]; description: TextPart[] }>
}

export interface FacetCount {
  value: string
  count: number
}

export interface TextPart {
  text: string
  match: boolean
}

export interface ProductFilters {
  categories: string[]
  brands: string[]
}

export interface FieldError {
  field: string
  message: string
}

export class ApiError extends Error {
  readonly fieldErrors: FieldError[]

  constructor(message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.fieldErrors = fieldErrors
  }
}

export async function request<T>(path: string, init?: RequestInit): Promise<T> {
  let response: Response
  try {
    response = await fetch(path, init)
  } catch {
    throw new ApiError('Could not reach the server. Is the API running?')
  }
  if (!response.ok) {
    // Errors are Problem Details JSON, unless a proxy answered instead of the API.
    const problem = await response.json().catch(() => null)
    throw new ApiError(problem?.detail ?? `Request failed (${response.status})`, problem?.errors)
  }
  // 204 means success with nothing to return.
  return response.status === 204 ? (undefined as T) : response.json()
}

export function saveProduct(input: ProductInput, id?: number): Promise<Product> {
  return request(id === undefined ? '/api/products' : `/api/products/${id}`, {
    method: id === undefined ? 'POST' : 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(input),
  })
}

export function deleteProduct(id: number): Promise<void> {
  return request(`/api/products/${id}`, { method: 'DELETE' })
}

interface Result<T> {
  path: string
  data?: T
  error?: ApiError
}

// Loads a path, and ignores the answer if the page has moved on to another path.
// A null path loads nothing.
export function useApi<T>(path: string | null): { data?: T; error?: ApiError } {
  const [result, setResult] = useState<Result<T>>()

  useEffect(() => {
    if (path === null) return
    const controller = new AbortController()
    const finish = (next: Result<T>) => {
      if (!controller.signal.aborted) setResult(next)
    }
    request<T>(path, { signal: controller.signal }).then(
      (data) => finish({ path, data }),
      (error) => finish({ path, error }),
    )
    return () => controller.abort()
  }, [path])

  return result && result.path === path ? result : {}
}

const currency = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })

export function formatPrice(price: number): string {
  return currency.format(price)
}
