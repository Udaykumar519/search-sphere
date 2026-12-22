import { useState, type FormEvent } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError, saveProduct, useApi, type Product } from '../api'

export function NewProductPage() {
  return <ProductForm />
}

export function EditProductPage() {
  const { id = '' } = useParams()
  const { data: product, error } = useApi<Product>(`/api/products/${encodeURIComponent(id)}`)

  if (error) return <p role="alert" className="error">{error.message}</p>
  if (!product) return <p role="status">Loading product…</p>
  return <ProductForm key={product.id} product={product} />
}

function ProductForm({ product }: { product?: Product }) {
  const navigate = useNavigate()
  const [error, setError] = useState<ApiError>()
  const [saving, setSaving] = useState(false)

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const text = (name: string) => String(form.get(name) ?? '').trim()
    const number = (name: string) => (text(name) === '' ? null : Number(text(name)))

    setSaving(true)
    setError(undefined)
    try {
      const saved = await saveProduct({
        name: text('name'),
        description: text('description'),
        brand: text('brand'),
        category: text('category'),
        price: number('price'),
        rating: number('rating'),
        inStock: form.has('inStock'),
        tags: text('tags').split(',').map((tag) => tag.trim()).filter(Boolean),
      }, product?.id)
      navigate(`/products/${saved.id}`)
    } catch (cause) {
      setError(cause instanceof ApiError ? cause : new ApiError('Something went wrong'))
      setSaving(false)
    }
  }

  // A bad tag is reported as "tags[1]", so match on the part before the bracket.
  const errorFor = (name: string) =>
    error?.fieldErrors.filter((problem) => problem.field.split('[')[0] === name)
      .map((problem) => problem.message).join(', ')

  const field = (name: string) => {
    const message = errorFor(name)
    return {
      input: { name, 'aria-invalid': Boolean(message), 'aria-describedby': message ? `${name}-error` : undefined },
      message: message && <span id={`${name}-error`} className="error">{message}</span>,
    }
  }
  const name = field('name')
  const description = field('description')
  const brand = field('brand')
  const category = field('category')
  const price = field('price')
  const rating = field('rating')
  const tags = field('tags')

  // noValidate: the API's rules are the single source of truth for error messages.
  return (
    <form className="product-form" noValidate onSubmit={handleSubmit}>
      <h1>{product ? 'Edit product' : 'Add product'}</h1>
      {error && <p role="alert" className="error">{error.message}</p>}
      <div><label>Name <input {...name.input} defaultValue={product?.name} /></label>{name.message}</div>
      <div>
        <label>Description <textarea {...description.input} rows={4} defaultValue={product?.description} /></label>
        {description.message}
      </div>
      <div><label>Brand <input {...brand.input} defaultValue={product?.brand} /></label>{brand.message}</div>
      <div><label>Category <input {...category.input} defaultValue={product?.category} /></label>{category.message}</div>
      <div>
        <label>Price <input {...price.input} type="number" step="0.01" defaultValue={product?.price} /></label>
        {price.message}
      </div>
      <div>
        <label>Rating (0 to 5) <input {...rating.input} type="number" step="0.1" defaultValue={product?.rating} /></label>
        {rating.message}
      </div>
      <div>
        <label>Tags, separated by commas <input {...tags.input} defaultValue={product?.tags.join(', ')} /></label>
        {tags.message}
      </div>
      <label className="checkbox">
        <input name="inStock" type="checkbox" defaultChecked={product?.inStock ?? true} /> In stock
      </label>
      <div className="actions">
        <button type="submit" disabled={saving}>{saving ? 'Saving…' : 'Save'}</button>
        <Link to={product ? `/products/${product.id}` : '/'}>Cancel</Link>
      </div>
    </form>
  )
}
