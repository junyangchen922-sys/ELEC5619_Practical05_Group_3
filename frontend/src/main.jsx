import './design/styles.css'
import './design/refinement.css'
import './design/home-reference.css'
import './design/integration.css'
import './design/money-pages.css'
import './design/review-tags.css'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'


import App from './App.jsx'

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>,
)
