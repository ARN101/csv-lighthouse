/**
 * Merges a poll result into the local rows (a Map id -> row). Pure function, easy to test.
 * - rows with a pending local edit are skipped (our own PATCH will return the newest copy)
 * - a row replaces the local one only when its version is newer
 * Returns true when anything changed.
 */
export function mergeChanges(rowsById, changes, pendingIds = new Set()) {
  let changed = false;
  for (const row of changes.rows || []) {
    if (pendingIds.has(row.id)) continue;
    const current = rowsById.get(row.id);
    if (!current || row.version > current.version) {
      rowsById.set(row.id, row);
      changed = true;
    }
  }
  for (const id of changes.deletedIds || []) {
    if (rowsById.delete(id)) changed = true;
  }
  return changed;
}

export function sortedRows(rowsById) {
  return [...rowsById.values()].sort((a, b) => a.position - b.position);
}
