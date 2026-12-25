import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), "");
  const proxyTarget = env.VITE_PROXY_TARGET || "http://backend:8080";

  return {
    plugins: [react()],
    optimizeDeps: {
      include: ["@stomp/stompjs", "sockjs-client"],
    },
    server: {
      host: true,
      port: 5173,
      allowedHosts: ["docky.co.kr", "www.docky.co.kr"],
      proxy: {
        "/api": {
          target: proxyTarget,
          changeOrigin: true,
          secure: false,
          rewrite: (path) => path.replace(/^\/api/, ""),
        },
        "/ws": {
          target: proxyTarget,
          ws: true,
          changeOrigin: true,
        },
      },
    },
    build: {
      outDir: "dist",
      emptyOutDir: true,
      sourcemap: false,
      rollupOptions: {
        output: {
          manualChunks(id) {
            if (id.includes("node_modules/three/build/three.core.js")) return "three-core";
            if (id.includes("node_modules/three/build/three.module.js")) return "three-webgl";
            if (id.includes("node_modules/react/") || id.includes("node_modules/react-dom/") || id.includes("node_modules/react-router")) return "vendor";
            if (id.includes("node_modules/motion/")) return "motion";
            if (id.includes("node_modules/axios/") || id.includes("node_modules/date-fns/")) return "utils";
            if (id.includes("node_modules/@stomp/stompjs/") || id.includes("node_modules/sockjs-client/")) return "stomp";
            return undefined;
          },
        },
      },
    },
  };
});
