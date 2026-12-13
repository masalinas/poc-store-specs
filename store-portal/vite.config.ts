import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

const productApiTarget = process.env.VITE_PRODUCT_API_TARGET || 'http://localhost:8080';
const stockApiTarget = process.env.VITE_STOCK_API_TARGET || 'http://localhost:8081';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/api/v1/products': {
        target: productApiTarget,
        changeOrigin: true,
      },
      '/api/v1/stock': {
        target: stockApiTarget,
        changeOrigin: true,
      },
    },
  },
  test: {
    environment: 'jsdom',
    globals: true,
    setupFiles: './src/test/setup.ts',
    css: false,
  },
});
