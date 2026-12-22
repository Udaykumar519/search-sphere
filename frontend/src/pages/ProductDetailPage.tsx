import { Link, useParams } from 'react-router'
import { formatPrice, useApi, type Product } from '../api'

export function ProductDetailPage() {
  const { id = '' } = useParams()
  const { data: product, error } = useApi<Product>(`/api/products/${encodeURIComponent(id)}`)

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
      <Link to={`/products/${product.id}/edit`} className="button">Edit product</Link>
    </article>
  )
}
