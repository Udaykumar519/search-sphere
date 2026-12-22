import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { formatPrice, useApi, type ProductFilters, type ProductPage } from '../api'

const FILTER_NAMES = ['q', 'category', 'brand', 'inStock', 'minPrice', 'maxPrice', 'sort'] as const
type Filters = Record<(typeof FILTER_NAMES)[number], string>

const PAGE_SIZE = '24'

const isSearch = (filters: Filters) => filters.q.trim() !== ''

function readFilters(params: URLSearchParams): Filters {
  const filters = Object.fromEntries(FILTER_NAMES.map((name) => [name, params.get(name) ?? ''])) as Filters
  // Sorting by name only exists when browsing, and best match only when searching.
  if (filters.sort === (isSearch(filters) ? 'name' : 'relevance')) filters.sort = ''
  return filters
}

function toParams(filters: Filters): URLSearchParams {
  return new URLSearchParams(Object.entries(filters).filter(([, value]) => value.trim() !== ''))
}

export function ProductListPage() {
  // Filters live in the URL, so results can be bookmarked and the Back button works.
  const [params, setParams] = useSearchParams()
  const [draft, setDraft] = useState(() => readFilters(params))
  useEffect(() => setDraft(readFilters(params)), [params])

  const page = Math.max(1, Math.floor(Number(params.get('page'))) || 1)
  const filters = readFilters(params)
  const searching = isSearch(filters)
  const query = toParams(filters)
  query.set('page', String(page - 1)) // the API counts pages from 0
  query.set('size', PAGE_SIZE)

  const { data, error } = useApi<ProductPage>(`${searching ? '/api/search' : '/api/products'}?${query}`)
  const { data: options } = useApi<ProductFilters>('/api/products/filters')

  // Changing a filter returns to page 1, because the old page may no longer exist.
  const apply = (change: Partial<Filters> = {}) => setParams(toParams({ ...draft, ...change }))

  const goToPage = (next: number) => {
    const nextParams = toParams(filters)
    nextParams.set('page', String(next))
    setParams(nextParams)
    window.scrollTo(0, 0)
  }

  return (
    <>
      <h1>Products</h1>
      <form
        className="filters"
        noValidate
        onSubmit={(event) => {
          event.preventDefault()
          apply()
        }}
      >
        <label className="wide">
          Search products
          <input type="search" value={draft.q} onChange={(e) => setDraft({ ...draft, q: e.target.value })} />
        </label>
        <label>
          Category
          <select value={draft.category} onChange={(e) => apply({ category: e.target.value })}>
            <option value="">All</option>
            {options?.categories.map((category) => <option key={category}>{category}</option>)}
          </select>
        </label>
        <label>
          Brand
          <select value={draft.brand} onChange={(e) => apply({ brand: e.target.value })}>
            <option value="">All</option>
            {options?.brands.map((brand) => <option key={brand}>{brand}</option>)}
          </select>
        </label>
        <label>
          Min price
          <input type="number" min="0" value={draft.minPrice}
            onChange={(e) => setDraft({ ...draft, minPrice: e.target.value })} />
        </label>
        <label>
          Max price
          <input type="number" min="0" value={draft.maxPrice}
            onChange={(e) => setDraft({ ...draft, maxPrice: e.target.value })} />
        </label>
        <label>
          Sort by
          <select value={draft.sort} onChange={(e) => apply({ sort: e.target.value })}>
            {searching && <option value="">Best match</option>}
            <option value={searching ? 'newest' : ''}>Newest</option>
            <option value="price_asc">Price: low to high</option>
            <option value="price_desc">Price: high to low</option>
            <option value="rating">Highest rated</option>
            {!searching && <option value="name">Name</option>}
          </select>
        </label>
        <label className="checkbox">
          <input type="checkbox" checked={draft.inStock === 'true'}
            onChange={(e) => apply({ inStock: e.target.checked ? 'true' : '' })} />
          In stock only
        </label>
        <div className="actions">
          <button type="submit">Search</button>
          <button type="button" className="secondary" onClick={() => setParams({})}>Clear</button>
        </div>
      </form>

      {error && (
        <p role="alert" className="error">
          {error.fieldErrors.map((problem) => problem.message).join('. ') || error.message}
        </p>
      )}
      {!data && !error && <p role="status">Loading products…</p>}
      {data && (
        <>
          <div role="status">
            {data.correctedQuery && (
              <p>No results for “{filters.q}”. Showing results for <strong>{data.correctedQuery}</strong>.</p>
            )}
            <p>{data.totalItems.toLocaleString('en-US')} products found</p>
          </div>
          <ul className="grid">
            {data.items.map((product) => (
              <li key={product.id} className="card">
                <p className="muted">{product.brand} · {product.category}</p>
                <h2><Link to={`/products/${product.id}`}>{product.name}</Link></h2>
                <p className="price">{formatPrice(product.price)}</p>
                <p className="muted">
                  Rated {product.rating.toFixed(1)} / 5 · {product.inStock ? 'In stock' : 'Out of stock'}
                </p>
              </li>
            ))}
          </ul>
          {data.totalPages > 0 && (
            <nav className="paging" aria-label="Pages">
              <button type="button" disabled={page <= 1}
                onClick={() => goToPage(Math.min(page - 1, data.totalPages))}>Previous</button>
              <span>Page {page} of {data.totalPages}</span>
              <button type="button" disabled={page >= data.totalPages} onClick={() => goToPage(page + 1)}>Next</button>
            </nav>
          )}
        </>
      )}
    </>
  )
}
