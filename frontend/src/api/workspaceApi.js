import { request } from './client.js';

export const workspaceApi = {
  list: () => request('/api/workspaces'),
  create: (name) => request('/api/workspaces', { method: 'POST', body: { name } }),
  get: (id) => request(`/api/workspaces/${id}`),
  join: (inviteCode) => request('/api/workspaces/join', { method: 'POST', body: { inviteCode } }),
  newInviteCode: (id) => request(`/api/workspaces/${id}/invite-code`, { method: 'POST' }),
  removeMember: (id, userId) => request(`/api/workspaces/${id}/members/${userId}`, { method: 'DELETE' }),
};
