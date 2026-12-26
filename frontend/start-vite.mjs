import { createServer } from 'vite';

const server = await createServer({
  server: {
    host: '0.0.0.0',
    port: 5173,
    strictPort: true,
  },
});

await server.listen();
server.printUrls();

// Keep process alive when started headless without interactive stdin on Windows.
setInterval(() => {}, 60_000);
