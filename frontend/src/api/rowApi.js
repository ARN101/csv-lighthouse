import { request } from './client.js';

export const rowApi = {
  list: (fileId) => request(`/api/files/${fileId}/rows`),
  changes: (fileId, since) => request(`/api/files/${fileId}/rows/changes?since=${encodeURIComponent(since)}`),
  create: (fileId, afterRowId, data) => request(`/api/files/${fileId}/rows`, { method: 'POST', body: { afterRowId, data } }),
  update: (rowId, patch) => request(`/api/rows/${rowId}`, { method: 'PATCH', body: patch }),
  bulk: (fileId, rowIds, action, status) => request(`/api/files/${fileId}/rows/bulk`, { method: 'POST', body: { rowIds, action, status } }),
};
