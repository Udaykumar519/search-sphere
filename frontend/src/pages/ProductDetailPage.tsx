import { useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { ApiError, deleteProduct, formatPrice, useApi, type Product } from '../api'

export function ProductDetailPage() {
  const { id = '' } = useParams()
  const { data: product, error } = useApi<Product>(`/api/products/${encodeURIComponent(id)}`)

  const navigate = useNavigate()
  const [deleteError, setDeleteError] = useState<string>()

  async function handleDelete(target: Product) {
    if (!window.confirm(`Delete "${target.name}"? This cannot be undone.`)) return
    try {
      await deleteProduct(target.id)
      navigate('/')
    } catch (cause) {
      setDeleteError(cause instanceof ApiError ? cause.message : 'Something went wrong')
    }
  }

  if (error) {
    return (
      <>
        <p role="alert" className="error">{error.message}</p>
        <Link to="/">Back to products</Link>
      </>
    )
  }
  if (!product) return <p role="status">Loading product…</p>

  return (
    <article className="detail">
      <Link to="/">Back to products</Link>
      <p className="muted">{product.brand} · {product.category}</p>
      <h1>{product.name}</h1>
      <p className="price">{formatPrice(product.price)}</p>
      <p>{product.description}</p>
      <p>Rated {product.rating.toFixed(1)} / 5 · {product.inStock ? 'In stock' : 'Out of stock'}</p>
      {product.tags.length > 0 && <p className="muted">Tags: {product.tags.join(', ')}</p>}
      <p className="muted">Last updated {new Date(product.updatedAt).toLocaleString()}</p>
      {deleteError && <p role="alert" className="error">{deleteError}</p>}
      <div className="actions">
        <Link to={`/products/${product.id}/edit`} className="button">Edit product</Link>
        <button type="button" className="danger" onClick={() => handleDelete(product)}>Delete product</button>
      </div>
    </article>
  )
}
