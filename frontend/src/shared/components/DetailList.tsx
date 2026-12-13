type DetailListProps = {
  items: Array<{ label: string; value: string }>
}

export function DetailList({ items }: DetailListProps) {
  return (
    <dl className="grid gap-3">
      {items.map(({ label, value }) => (
        <div key={label} className="grid min-w-0 gap-0.5">
          <dt className="text-xs text-muted-foreground">{label}</dt>
          <dd className="font-mono text-xs wrap-anywhere">{value}</dd>
        </div>
      ))}
    </dl>
  )
}
