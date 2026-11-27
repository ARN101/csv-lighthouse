import { defineConfig } from 'vite';

export default defineConfig({
  server: { port: 5173 },
  test: {
    environment: 'jsdom',
    include: ['src/**/*.test.js'],
  },
});
