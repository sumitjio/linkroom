import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const backend = process.env.LINKLOOM_BACKEND ?? 'http://127.0.0.1:8080';
const proxy = { '/api': backend, '/r/': backend };

export default defineConfig({
  plugins: [react()],
  server: { proxy, strictPort: true },
  preview: { proxy, strictPort: true },
});
