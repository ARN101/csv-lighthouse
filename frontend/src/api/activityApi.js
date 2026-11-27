import { request } from './client.js';

export const activityApi = {
  feed: (workspaceId, page = 0, size = 20) => request(`/api/workspaces/${workspaceId}/activity?page=${page}&size=${size}`),
};
