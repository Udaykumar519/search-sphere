import { Link, Route, Routes } from 'react-router'
import { EditProductPage, NewProductPage } from './pages/ProductFormPage'
import { IndexingPage } from './pages/IndexingPage'
import { ProductDetailPage } from './pages/ProductDetailPage'
import { ProductListPage } from './pages/ProductListPage'

export function App() {
  return (
    <>
      <header className="site-header">
        <Link to="/" className="logo">SearchSphere</Link>
        <nav aria-label="Main">
          <Link to="/admin/indexing">Indexing</Link>
          <Link to="/products/new">Add product</Link>
        </nav>
      </header>
      <main>
        <Routes>
          <Route path="/" element={<ProductListPage />} />
          <Route path="/products/new" element={<NewProductPage />} />
          <Route path="/products/:id" element={<ProductDetailPage />} />
          <Route path="/products/:id/edit" element={<EditProductPage />} />
          <Route path="/admin/indexing" element={<IndexingPage />} />
          <Route path="*" element={<p>Page not found. <Link to="/">Back to products</Link></p>} />
        </Routes>
      </main>
    </>
  )
}
