import {
  Ban, Check, ChevronLeft, ChevronRight, Clock, Copy, Download, ExternalLink, Eye, FileText, Flame, LogOut,
  Moon, PanelRight, Plus, RefreshCw, Rows3, Search, Sparkles, Sun, Trash2, Undo2, Upload, Users, X, Lightbulb, Link, History, Pencil,
} from 'lucide';

const ICONS = {
  ban: Ban, check: Check, left: ChevronLeft, right: ChevronRight, clock: Clock, copy: Copy, download: Download,
  external: ExternalLink, eye: Eye, file: FileText, flame: Flame, logout: LogOut, moon: Moon, panel: PanelRight,
  plus: Plus, refresh: RefreshCw, rows: Rows3, search: Search, sparkles: Sparkles, sun: Sun, trash: Trash2, undo: Undo2,
  upload: Upload, users: Users, x: X, logo: Lightbulb, link: Link, history: History, edit: Pencil,
};

/** Returns an inline SVG string for a lucide icon (decorative, hidden from screen readers). */
export function icon(name, size = '1em') {
  const node = ICONS[name];
  if (!node) return '';
  const children = node[2] || [];   // lucide icon = ['svg', attrs, [[tag, attrs], ...]]
  const parts = children
    .map(([tag, attrs]) => `<${tag} ${Object.entries(attrs).map(([k, v]) => `${k}="${v}"`).join(' ')}/>`)
    .join('');
  return `<svg class="icon" width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${parts}</svg>`;
}

export const STATUS_ICONS = { HOT: 'flame', FOLLOW_UP: 'clock', DISQUALIFIED: 'ban' };
