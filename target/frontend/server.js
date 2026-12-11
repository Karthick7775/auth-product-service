import { createApp } from './src/createApp.js';

const port = Number(process.env.PORT) || 3000;
const backendUrl = process.env.BACKEND_URL || 'http://localhost:8080';

createApp({ backendUrl }).listen(port, () => {
  console.log(`Stockroom UI:  http://localhost:${port}`);
  console.log(`Proxying /api -> ${backendUrl}`);
});
