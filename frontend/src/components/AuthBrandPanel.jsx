import { Link } from 'react-router-dom'

export function AuthBrandPanel({ register = false }) {
  return <section className="auth-story">
    <img src="/images/auth-adventure.webp" alt="Friends exploring a mountain trail together" fetchPriority="high" />
    <div className="auth-photo-shade" />
    <Link className="brand" to="/">Trip<br /><em>Planner.</em></Link>
    <div className="auth-copy">
      <span className="eyebrow">THERE IS A WHOLE WORLD OUT THERE</span>
      <h2>{register ? <>Good things<br />start with<br /><em>a little plan.</em></> : <>Somewhere new.<br />Someone familiar.<br /><em>Something lasting.</em></>}</h2>
      <p>For the places you’ll go.<br />And the people you’ll go with.</p>
    </div>
    <span className="auth-edition">A LITTLE PLANNING. A LOT TO LOOK FORWARD TO.</span>
  </section>
}
