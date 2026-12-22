import { cleanup, fireEvent, render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { App } from './App'

const product = {
  id: 7, name: 'Trail Shoes', description: 'Grippy shoes', brand: 'Northpeak', category: 'Footwear',
  price: 89.5, rating: 4.5, inStock: true, tags: ['running', 'outdoor'],
  createdAt: '2026-12-01T09:00:00Z', updatedAt: '2026-12-01T09:00:00Z',
}

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status })

// Answers like the API does; individual tests override the save response.
let saveResponse: () => Response
const respond = async (url: string, init?: RequestInit) => {
  if (init?.method === 'POST' || init?.method === 'PUT') return saveResponse()
  if (url === '/api/products/filters') return json({ categories: ['Footwear', 'Home'], brands: ['Northpeak'] })
  if (url === '/api/products/7') return json(product)
  if (url.startsWith('/api/products?') || url.startsWith('/api/search?')) {
    return json({ items: [product], page: 0, size: 24, totalItems: 30, totalPages: 2 })
  }
  return json({ detail: 'Product 999 was not found' }, 404)
}
const fetchMock = vi.fn(respond)

const requested = () => fetchMock.mock.calls.map(([url]) => url)
const open = (path: string) => render(<MemoryRouter initialEntries={[path]}><App /></MemoryRouter>)

beforeEach(() => {
  saveResponse = () => json(product)
  fetchMock.mockImplementation(respond)
  vi.stubGlobal('fetch', fetchMock)
  vi.stubGlobal('scrollTo', vi.fn())
})

afterEach(() => {
  cleanup()
  fetchMock.mockClear()
  vi.unstubAllGlobals()
})

test('lists products and opens the details', async () => {
  open('/')
  await userEvent.click(await screen.findByRole('link', { name: 'Trail Shoes' }))

  await screen.findByRole('heading', { name: 'Trail Shoes', level: 1 })
  screen.getByText('$89.50')
  screen.getByText('Grippy shoes')
})

test('paging and filters are sent to the API, and a new filter returns to page 1', async () => {
  open('/')
  await userEvent.click(await screen.findByRole('button', { name: 'Next' }))
  await screen.findByText('Page 2 of 2')
  expect(requested()).toContain('/api/products?page=1&size=24')

  await userEvent.selectOptions(screen.getByLabelText('Category'), 'Footwear')
  await screen.findByText('Page 1 of 2')
  expect(requested()).toContain('/api/products?category=Footwear&page=0&size=24')

  await userEvent.type(screen.getByLabelText('Search products'), 'shoes{Enter}')
  await screen.findByText('30 products found')
  expect(requested()).toContain('/api/search?q=shoes&category=Footwear&page=0&size=24')
})

test('sort options follow the mode, and a sort the search does not support is dropped', async () => {
  open('/?sort=name')
  await screen.findByText('30 products found')
  expect(requested()).toContain('/api/products?sort=name&page=0&size=24')

  await userEvent.type(screen.getByLabelText('Search products'), 'shoes{Enter}')
  const bestMatch = await screen.findByRole<HTMLOptionElement>('option', { name: 'Best match' })
  expect(bestMatch.selected).toBe(true)
  expect(screen.queryByRole('option', { name: 'Name' })).toBeNull()
  expect(requested()).toContain('/api/search?q=shoes&page=0&size=24')
})

const searchPage = (extra: object) => ({ items: [product], page: 0, size: 24, totalItems: 1, totalPages: 1, ...extra })

test('shows counts, highlights and the selected filter', async () => {
  fetchMock.mockImplementation(async (url: string) => url.startsWith('/api/search?')
    ? json(searchPage({
        partialMatch: true,
        facets: { categories: [{ value: 'Footwear', count: 12 }], brands: [] },
        highlights: { 7: { name: [{ text: 'Trail ', match: false }, { text: 'Shoes', match: true }], description: [] } },
      }))
    : json({ categories: [], brands: [] }))
  open('/?q=shoes&brand=Northpeak')

  await screen.findByRole('option', { name: 'Footwear (12)' })
  screen.getByText(/No product matches all your words/)
  expect(screen.getByRole('link', { name: 'Trail Shoes' }).querySelector('mark')?.textContent).toBe('Shoes')
  // Northpeak has no count, but it is the active filter, so it must stay visible.
  expect(screen.getByLabelText<HTMLSelectElement>('Brand').value).toBe('Northpeak')
})

test('choosing a suggestion searches for it', async () => {
  fetchMock.mockImplementation(async (url: string) => url.startsWith('/api/search/suggestions')
    ? json({ suggestions: ['Trail Shoes'] }) : respond(url))
  open('/')
  const input = await screen.findByLabelText('Search products')
  await userEvent.type(input, 'tra')
  await vi.waitFor(() => expect(document.querySelector('#suggestions option')).not.toBeNull())
  expect(requested().filter((url) => url.includes('suggestions'))).toEqual(['/api/search/suggestions?q=tra'])

  fireEvent.change(input, { target: { value: 'Trail Shoes' } }) // what a browser does when one is picked
  await vi.waitFor(() => expect(requested()).toContain('/api/search?q=Trail+Shoes&page=0&size=24'))
})

test('an empty result offers to remove the filters but keeps the search', async () => {
  fetchMock.mockImplementation(async (url: string) => url.includes('category=')
    ? json(searchPage({ items: [], totalItems: 0, totalPages: 0 })) : respond(url))
  open('/?q=shoes&category=Home')

  await userEvent.click(await screen.findByRole('button', { name: 'Remove filters' }))
  await screen.findByText('30 products found')
  expect(requested()).toContain('/api/search?q=shoes&page=0&size=24')
})

test('says when a misspelled search was corrected', async () => {
  fetchMock.mockImplementation(async (url: string) => url.startsWith('/api/search?')
    ? json({ items: [product], page: 0, size: 24, totalItems: 1, totalPages: 1, correctedQuery: 'shoes' })
    : json({ categories: [], brands: [] }))
  open('/?q=sheos')

  const correction = await screen.findByText(/No results for/)
  expect(correction.textContent).toBe('No results for “sheos”. Showing results for shoes.')
})

test('shows the API message for an unknown product', async () => {
  open('/products/999')
  expect((await screen.findByRole('alert')).textContent).toBe('Product 999 was not found')
})

test('shows a clear message when the API is unreachable', async () => {
  fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))
  open('/products/7')
  expect((await screen.findByRole('alert')).textContent).toContain('Could not reach the server')
})

test('shows validation errors next to their fields and keeps the input', async () => {
  saveResponse = () => json({
    detail: 'One or more fields are invalid',
    errors: [{ field: 'price', message: 'must not be null' }, { field: 'tags[0]', message: 'is too long' }],
  }, 400)
  open('/products/new')
  await userEvent.type(screen.getByLabelText('Name'), 'Mug')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await screen.findByText('must not be null')
  screen.getByText('is too long')
  expect(screen.getByLabelText('Price').getAttribute('aria-invalid')).toBe('true')
  expect(screen.getByLabelText<HTMLInputElement>('Name').value).toBe('Mug')
})

test('edits a product and returns to its page', async () => {
  open('/products/7/edit')
  const price = await screen.findByLabelText('Price')
  await userEvent.clear(price)
  await userEvent.type(price, '75.25')
  await userEvent.click(screen.getByRole('button', { name: 'Save' }))

  await screen.findByRole('link', { name: 'Edit product' })
  const [url, init] = fetchMock.mock.calls.find(([, options]) => options?.method === 'PUT')!
  expect(url).toBe('/api/products/7')
  expect(JSON.parse(String(init!.body))).toEqual({
    name: 'Trail Shoes', description: 'Grippy shoes', brand: 'Northpeak', category: 'Footwear',
    price: 75.25, rating: 4.5, inStock: true, tags: ['running', 'outdoor'],
  })
})

test('the indexing page shows problems and reports the result of a check', async () => {
  fetchMock.mockImplementation(async (url: string) => url === '/api/admin/reconcile'
    ? json({ missing: 2, outdated: 1, removed: 0 })
    : json({
        unpublished: 3, oldestUnpublishedSeconds: 42, consumerLag: null, consumerError: null, deadLetterCount: 1,
        deadLetters: [{ id: 1, productId: 7, payload: '{}', error: 'bad data', failedAt: product.updatedAt }],
      }))
  open('/admin/indexing')

  await screen.findByText('oldest: 42 s')
  screen.getByText(/Kafka cannot be reached/)
  screen.getByText('bad data')
  await userEvent.click(screen.getByRole('button', { name: 'Check index' }))
  await screen.findByText('Check finished: 2 missing, 1 outdated, 0 removed.')
})

test('deletes a product only after confirmation', async () => {
  const confirm = vi.fn(() => false)
  vi.stubGlobal('confirm', confirm)
  fetchMock.mockImplementation(async (url: string, init?: RequestInit) =>
    init?.method === 'DELETE' ? new Response(null, { status: 204 }) : respond(url, init))
  const deletions = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'DELETE').map(([url]) => url)
  open('/products/7')

  const button = await screen.findByRole('button', { name: 'Delete product' })
  await userEvent.click(button)
  expect(deletions()).toEqual([])

  confirm.mockReturnValue(true)
  await userEvent.click(button)
  await screen.findByRole('heading', { name: 'Products' })
  expect(deletions()).toEqual(['/api/products/7'])
})
