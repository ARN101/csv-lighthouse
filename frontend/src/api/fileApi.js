import { request, requestBlob } from './client.js';

export const fileApi = {
  list: (workspaceId) => request(`/api/workspaces/${workspaceId}/files`),
  upload: (workspaceId, file) => {
    const form = new FormData();
    form.append('file', file);
    return request(`/api/workspaces/${workspaceId}/files`, { method: 'POST', form });
  },
  get: (id) => request(`/api/files/${id}`),
  update: (id, patch) => request(`/api/files/${id}`, { method: 'PATCH', body: patch }),
  remove: (id) => request(`/api/files/${id}`, { method: 'DELETE' }),
  addColumn: (id, name, afterColumn) => request(`/api/files/${id}/columns`, { method: 'POST', body: { name, afterColumn } }),
  deleteColumn: (id, name) => request(`/api/files/${id}/columns/${encodeURIComponent(name)}`, { method: 'DELETE' }),
  getProgress: (id) => request(`/api/files/${id}/progress`),
  saveProgress: (id, lastRowIndex) => request(`/api/files/${id}/progress`, { method: 'PUT', body: { lastRowIndex } }),
  exportCsv: (id, mode, { ids = [], q = '' } = {}) => {
    const params = new URLSearchParams({ mode });
    if (ids.length) params.set('ids', ids.join(','));
    if (q) params.set('q', q);
    return requestBlob(`/api/files/${id}/export?${params}`);
  },
  // cleaning (runs on the server)
  scanDuplicates: (id, key) => request(`/api/files/${id}/clean/duplicates/scan`, { method: 'POST', body: { key } }),
  purgeDuplicates: (id, key) => request(`/api/files/${id}/clean/duplicates/purge`, { method: 'POST', body: { key } }),
  stripTracking: (id) => request(`/api/files/${id}/clean/strip-tracking`, { method: 'POST', body: {} }),
  extractDomain: (id, sourceColumn, targetColumn) => request(`/api/files/${id}/clean/extract-domain`, { method: 'POST', body: { sourceColumn, targetColumn } }),
  findReplace: (id, body) => request(`/api/files/${id}/clean/find-replace`, { method: 'POST', body }),
};
