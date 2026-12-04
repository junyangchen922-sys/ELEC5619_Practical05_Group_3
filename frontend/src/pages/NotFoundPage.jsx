import { Link } from 'react-router-dom'
import { PagePlaceholder } from '../components/PagePlaceholder'

export function NotFoundPage() {
  return (
    <>
      <PagePlaceholder
        eyebrow="404"
        title="Page not found"
        description="The page you requested does not exist."
      />
      <Link className="not-found-link" to="/trips">Back to trips</Link>
    </>
  )
}
