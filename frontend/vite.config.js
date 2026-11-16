import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

// Genera un unico bundle IIFE (hotelgo-rb.js + hotelgo-rb.css) que Spring sirve desde /rb/.
// Las plantillas Thymeleaf montan los componentes con <div data-rb="Nombre" data-props='{...}'>.
export default defineConfig({
  plugins: [react()],
  define: { 'process.env.NODE_ENV': JSON.stringify('production') },
  build: {
    outDir: '../src/main/resources/static/rb',
    emptyOutDir: true,
    cssCodeSplit: false,
    lib: {
      entry: 'src/main.jsx',
      name: 'HotelGoRB',
      formats: ['iife'],
      fileName: () => 'hotelgo-rb.js',
      cssFileName: 'hotelgo-rb'
    }
  }
});
