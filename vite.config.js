import { defineConfig } from 'vite';

export default defineConfig(({ command }) => ({
  base: command === 'build' ? '/test_xr_app/' : '/',
  server: {
    host: '0.0.0.0',
    port: 5173
  }
}));
