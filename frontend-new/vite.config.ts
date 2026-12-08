import path from "node:path";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

const backend = "http://localhost:9090";
// GET /login and /signup are frontend pages; only the POSTs go to the backend
const pageOnGet = (req: { method?: string; url?: string }) => (req.method === "GET" ? req.url : undefined);

// https://vite.dev/config/
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { "@": path.resolve(__dirname, "./src") },
  },
  server: {
    port: 5173,
    proxy: {
      "/gameWS": { target: backend, ws: true }, // must stay before "/game" (prefix match)
      "/game": backend,
      "/user": backend,
      "/api": backend,
      "/v3": backend,
      "/logout": backend,
      "/login": { target: backend, bypass: pageOnGet },
      "/signup": { target: backend, bypass: pageOnGet },
    },
  },
});
