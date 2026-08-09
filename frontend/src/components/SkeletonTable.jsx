export function SkeletonTable({ rows = 5 }) {
  return (
    <div className="skeleton-table" role="status" aria-busy="true">
      <span className="sr-only">Loading records</span>
      {Array.from({ length: rows }, (_, index) => (
        <div className="skeleton-row" key={index} aria-hidden="true">
          <span /><span /><span /><span />
        </div>
      ))}
    </div>
  );
}
