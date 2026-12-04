export function PagePlaceholder({ eyebrow, title, description }) {
  return (
    <section className="page-card">
      <p className="eyebrow">{eyebrow}</p>
      <h1>{title}</h1>
      <p>{description}</p>
    </section>
  )
}
